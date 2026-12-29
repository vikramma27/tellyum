// Platelore food studio: a small SDF path tracer. All shapes and materials are procedural.
// Units are centimetres, y is up, +z points at the viewer, the leaf is the plane y=0.
const CORE = String.raw`#version 300 es
precision highp float; precision highp int;
uniform vec2 uRes; uniform int uN; uniform vec2 uHalf; uniform vec3 uTarget; uniform vec3 uBound; uniform float uExpo;
out vec4 O;
#define PI 3.14159265
#define sat(x) clamp(x,0.,1.)
// ---------- random ----------
uint gs; 
uint pcg(uint v){uint s=v*747796405u+2891336453u;uint w=((s>>((s>>28u)+4u))^s)*277803737u;return (w>>22u)^w;}
float rnd(){gs=pcg(gs);return float(gs>>8u)/16777216.;}
vec2 seq(int k){ // low-discrepancy pair for the first bounce
  uint a=pcg(uint(gl_FragCoord.x)+pcg(uint(gl_FragCoord.y)+pcg(uint(k)*77u)));uint b=pcg(a);
  vec2 c=k==0?vec2(.7548776662,.5698402910):(k==1?vec2(.4142135624,.7320508076):vec2(.6180339887,.2360679775));
  return fract(vec2(float(a>>8u),float(b>>8u))/16777216.+fract(float(uN)*c));}
// ---------- noise ----------
float h11(float n){return fract(sin(n*12.9898)*43758.5453);}
uint uh(ivec3 c){return pcg(uint(c.x)+pcg(uint(c.y)+pcg(uint(c.z))));}
float h13(ivec3 c){return float(uh(c)>>8u)/16777216.;}
vec4 h4(ivec3 c){uint a=uh(c);uint b=pcg(a),d=pcg(b),e=pcg(d);return vec4(float(a>>8u),float(b>>8u),float(d>>8u),float(e>>8u))/16777216.;}
float ns(vec3 p){vec3 i=floor(p),f=p-i;f=f*f*f*(f*(f*6.-15.)+10.);ivec3 c=ivec3(i);
 return mix(mix(mix(h13(c),h13(c+ivec3(1,0,0)),f.x),mix(h13(c+ivec3(0,1,0)),h13(c+ivec3(1,1,0)),f.x),f.y),
 mix(mix(h13(c+ivec3(0,0,1)),h13(c+ivec3(1,0,1)),f.x),mix(h13(c+ivec3(0,1,1)),h13(c+ivec3(1,1,1)),f.x),f.y),f.z);}
float fbm(vec3 p){float a=.5,s=0.;for(int i=0;i<4;i++){s+=a*ns(p);p=p*2.03+vec3(7.1,3.3,5.7);a*=.5;}return s/.9375;}
float ns2(vec2 p){return ns(vec3(p,.5));}
vec3 vor(vec3 p){ // F1, F2, cell id
 ivec3 c=ivec3(floor(p));vec3 f=fract(p);float a=9.,b=9.,id=0.;
 for(int k=-1;k<=1;k++)for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){ivec3 o=ivec3(i,j,k);vec4 r=h4(c+o);vec3 d=vec3(o)+r.xyz-f;float l=dot(d,d);
  if(l<a){b=a;a=l;id=r.w;}else if(l<b)b=l;}
 return vec3(sqrt(a),sqrt(b),id);}
// ---------- shapes ----------
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
float smin(float a,float b,float k){float h=max(k-abs(a-b),0.)/k;return min(a,b)-h*h*k*.25;}
float smax(float a,float b,float k){return -smin(-a,-b,k);}
float ell(vec3 p,vec3 r){float k0=length(p/r),k1=length(p/(r*r));return k0<.001?-min(r.x,min(r.y,r.z)):k0*(k0-1.)/k1;}
float cap(vec3 p,float h,float r){p.x-=clamp(p.x,-h,h);return length(p)-r;}
float box(vec3 p,vec3 b,float r){vec3 q=abs(p)-b+r;return length(max(q,0.))+min(max(q.x,max(q.y,q.z)),0.)-r;}
float cyl(vec3 p,float r,float h,float e){vec2 d=vec2(length(p.xz)-r+e,abs(p.y)-h+e);return min(max(d.x,d.y),0.)+length(max(d,0.))-e;}
float tor(vec3 p,float R,float r){return length(vec2(length(p.xz)-R,p.y))-r;}
float seg(vec2 p,vec2 a,vec2 b){vec2 q=p-a,d=b-a;return length(q-d*clamp(dot(q,d)/dot(d,d),0.,1.));}
float bez(vec2 pos,vec2 A,vec2 B,vec2 C){vec2 a=B-A,b=A-2.*B+C,c=a*2.,d=A-pos;float kk=1./dot(b,b),kx=kk*dot(a,b),ky=kk*(2.*dot(a,a)+dot(d,b))/3.,kz=kk*dot(d,a);
 float res,p=ky-kx*kx,p3=p*p*p,q=kx*(2.*kx*kx-3.*ky)+kz,h=q*q+4.*p3;
 if(h>=0.){h=sqrt(h);vec2 x=(vec2(h,-h)-q)/2.;vec2 uv=sign(x)*pow(abs(x),vec2(1./3.));float t=clamp(uv.x+uv.y-kx,0.,1.);vec2 w=d+(c+b*t)*t;res=dot(w,w);}
 else{float z=sqrt(-p),v=acos(q/(p*z*2.))/3.,m=cos(v),n=sin(v)*1.732050808;vec3 t=clamp(vec3(m+m,-n-m,n-m)*z-kx,0.,1.);vec2 w=d+(c+b*t.x)*t.x,y=d+(c+b*t.y)*t.y;res=min(dot(w,w),dot(y,y));}
 return sqrt(res);}
float leafS(vec3 p,float L,float W){ // a small curled leaf blade lying along x
 float t=clamp(p.x/L,-1.,1.);p.y-=.10*L*(1.-t*t)-.35*abs(p.z)*(.6+.4*t);
 float w=W*pow(max(1.-t*t,0.),.75)*(1.-.35*t);
 vec2 q=vec2(max(abs(p.x)-L,0.),max(abs(p.z)-w,0.));return length(vec2(length(q),max(abs(p.y)-.012,0.)))*.8-.018;}
// ---------- scene state ----------
float gD,gM,gA; bool gGl=true,gWat=true;
void U(float d,float m,float a){if(d<gD){gD=d;gM=m;gA=a;}}
void U(float d,float m){U(d,m,0.);}
struct Mat{vec3 c;float ro;float f0;float me;float ss;float tl;float gl;vec3 ab;};
#define STEEL 1.
#define BRASS 2.
#define GLASS 3.
#define CLEAF 4.
#define SEED 5.
#define CORI 6.
#define CHILI 7.
#define ONION 8.
#define CARROT 9.
#define TOMATO 10.
#define COCO 11.
#define CASHEW 12.
#define PEA 13.
#define POTATO 14.
#define DRUM 15.
#define OIL 16.
#define WATER 17.
#define ICE 18.
#define MEAT 19.
#define GREENCH 20.
#define EGGW 21.
#define EGGY 22.
#define GHEE 23.
#define FROTH 24.
#define F(x) (50.+float(x))
float lathe_katori(vec3 p){vec2 q=vec2(length(p.xz),p.y);
 float d=min(seg(q,vec2(0,.1),vec2(2.3,.1)),bez(q,vec2(2.3,.1),vec2(4.05,.12),vec2(4.42,3.2)))-.055;
 return min(d,length(q-vec2(4.47,3.22))-.115);}
//DISH//
float map(vec3 p){gD=1e4;gM=0.;gA=0.;scene(p);return gD;}
void commonMat(vec3 p,vec3 n,float m,float a,inout Mat M){
 if(m==STEEL){float r=length(p.xz);M.c=vec3(.80,.785,.765);M.me=1.;M.ro=.13+.10*ns(vec3(p.y*26.+r*26.,1.5,atan(p.z,p.x)*1.2))+.05*fbm(p*2.);}
 else if(m==BRASS){float s=fbm(p*1.3);M.c=mix(vec3(.90,.63,.27),vec3(.80,.47,.17),s*s);M.me=1.;M.ro=.12+.12*ns(vec3(p.y*24.,1.5,atan(p.z,p.x)*1.5))+.12*s*s;}
 else if(m==GLASS){M.gl=1.;M.f0=.05;M.ro=.0;M.c=vec3(.975,.99,.98);}
 else if(m==WATER){M.gl=2.;M.f0=.02;M.ro=.0;M.c=vec3(1);}
 else if(m==ICE){M.c=vec3(.85,.92,.95);M.f0=.05;M.ro=.05;M.ss=.9;M.gl=1.;}
 else if(m==CLEAF){M.c=mix(vec3(.045,.13,.018),vec3(.10,.20,.03),fbm(p*3.+a*9.));M.ro=.24;M.f0=.05;M.tl=.3;}
 else if(m==SEED){M.c=vec3(.030,.017,.012);M.ro=.28;M.f0=.05;}
 else if(m==CORI){M.c=mix(vec3(.07,.21,.02),vec3(.16,.34,.04),a);M.ro=.4;M.tl=.35;}
 else if(m==CHILI){M.c=vec3(.26,.012,.006)*(.7+.6*fbm(p*4.));M.ro=.16;M.f0=.05;}
 else if(m==GREENCH){M.c=vec3(.16,.33,.03);M.ro=.18;M.f0=.05;M.ss=.1;}
 else if(m==ONION){M.c=mix(vec3(.66,.38,.30),vec3(.80,.62,.46),fbm(p*3.));M.ro=.2;M.ss=.25;}
 else if(m==CARROT){M.c=vec3(.82,.25,.025);M.ro=.25;M.ss=.12;}
 else if(m==TOMATO){M.c=vec3(.62,.05,.015);M.ro=.14;M.ss=.15;}
 else if(m==COCO){M.c=vec3(.88,.85,.77);M.ro=.45;M.ss=.12;}
 else if(m==CASHEW){M.c=mix(vec3(.80,.56,.27),vec3(.58,.30,.10),smoothstep(.35,.75,fbm(p*2.5+a*7.)));M.ro=.33;M.ss=.1;}
 else if(m==PEA){M.c=mix(vec3(.23,.40,.05),vec3(.33,.48,.08),a);M.ro=.25;M.ss=.12;}
 else if(m==POTATO){M.c=vec3(.80,.55,.16);M.ro=.4;M.ss=.15;}
 else if(m==DRUM){M.c=mix(vec3(.22,.28,.07),vec3(.40,.42,.14),smoothstep(.3,.7,ns(vec3(p.x*2.,atan(p.y,p.z)*3.,1.))));M.ro=.25;M.ss=.08;}
 else if(m==MEAT){M.c=mix(vec3(.26,.085,.03),vec3(.42,.17,.06),fbm(p*2.5));M.ro=.25;M.ss=.05;}
 else if(m==EGGW){M.c=vec3(.90,.875,.82);M.ro=.22;M.ss=.35;}
 else if(m==EGGY){M.c=mix(vec3(.90,.44,.045),vec3(.95,.55,.10),fbm(p*5.));M.ro=.5;M.ss=.15;}
 else if(m==FROTH){vec3 v=vor(p*6.);M.c=mix(vec3(.74,.52,.32),vec3(.60,.36,.18),smoothstep(.2,.6,v.x));M.ro=.2;M.ss=.12;}
}
Mat getMat(vec3 p,vec3 n,float m,float a){Mat M;M.c=vec3(.5);M.ro=.5;M.f0=.04;M.me=0.;M.ss=0.;M.tl=0.;M.gl=0.;M.ab=vec3(0);commonMat(p,n,m,a,M);if(m>=50.)dishMat(p,n,m-50.,a,M);else coat(p,n,m,a,M);return M;}
float bumpAll(vec3 p,float m){if(m>=50.)return bump(p,m-50.);
 if(m==CARROT||m==POTATO||m==COCO)return .02*fbm(p*7.);if(m==MEAT)return .10*fbm(p*vec3(3,3,8));if(m==CLEAF)return .01*ns(p*9.);
 if(m==STEEL||m==BRASS)return .0025*ns(p*1.7);if(m==ICE)return .06*ns(p*2.);return 0.;}
vec3 nor(vec3 p,float m){vec2 e=vec2(1,-1)*.012;vec3 r=vec3(0);
 vec3 a[4]=vec3[4](e.xyy,e.yyx,e.yxy,e.xxx);
 for(int i=0;i<4;i++){vec3 q=p+a[i];r+=sign(a[i])*(map(q)-bumpAll(q,m));}
 return normalize(r+1e-9);}
vec3 norS(vec3 p,float s){vec2 e=vec2(1,-1)*s;vec3 r=vec3(0);vec3 a[4]=vec3[4](e.xyy,e.yyx,e.yxy,e.xxx);
 for(int i=0;i<4;i++)r+=sign(a[i])*map(p+a[i]);return normalize(r+1e-9);}
// ---------- light ----------
const vec3 KD=normalize(vec3(-.62,.98,-.60)); // warm window, upper left and slightly behind the food
const float KA=.17; const vec3 KC=vec3(1.,.80,.56)*41.;
float slab(vec3 d,vec3 c,vec3 u,vec2 h,float s){vec3 v=cross(c,u);float z=dot(d,c);if(z<=0.)return 0.;vec2 q=abs(vec2(dot(d,u),dot(d,v))/z);return smoothstep(h.x+s,h.x-s,q.x)*smoothstep(h.y+s,h.y-s,q.y);}
vec3 env(vec3 d,bool key){
 vec3 c=mix(vec3(.075,.062,.055),vec3(.34,.33,.34),smoothstep(-.1,1.,d.y));
 c+=vec3(2.1,1.75,1.35)*slab(d,normalize(vec3(-.55,.55,-.75)),normalize(vec3(.8,0,-.6)),vec2(.55,.30),.10);
 c+=vec3(.62,.85,1.15)*1.15*slab(d,normalize(vec3(.95,.62,.25)),normalize(vec3(-.25,0,.95)),vec2(.55,.35),.16);
 c+=vec3(.9,.85,.8)*slab(d,normalize(vec3(.05,1.,.25)),vec3(1,0,0),vec2(.25,.5),.2);
 c+=vec3(1.,.90,.78)*.95*slab(d,normalize(vec3(-.45,.42,1.)),normalize(vec3(1.,0,.45)),vec2(.50,.34),.22);
 if(key){float a=acos(clamp(dot(d,KD),-1.,1.));c+=KC*smoothstep(KA*1.15,KA*.85,a);}
 return c;}
void basis(vec3 n,out vec3 t,out vec3 b){t=normalize(abs(n.y)<.9?cross(n,vec3(0,1,0)):cross(n,vec3(1,0,0)));b=cross(n,t);}
vec3 cosD(vec3 n,vec2 u){vec3 t,b;basis(n,t,b);float r=sqrt(u.x),a=6.2831853*u.y;return normalize(t*r*cos(a)+b*r*sin(a)+n*sqrt(max(0.,1.-u.x)));}
vec3 keyD(vec2 u){vec3 t,b;basis(KD,t,b);float r=sqrt(u.x)*KA,a=6.2831853*u.y;return normalize(KD+(t*cos(a)+b*sin(a))*r);}
const float KE=PI*KA*KA;
bool bnd(vec3 o,vec3 d,out vec2 t){vec3 c=vec3(0,uBound.y*.5,0),h=vec3(uBound.x,uBound.y*.5+.02,uBound.z);vec3 m=1./d,n=m*(o-c),k=abs(m)*h,a=-n-k,b=-n+k;t=vec2(max(max(a.x,a.y),a.z),min(min(b.x,b.y),b.z));return t.x<t.y&&t.y>0.;}
float march(vec3 o,vec3 d,int N){vec2 b;if(!bnd(o,d,b))return -1.;float t=max(b.x,.0);
 for(int i=0;i<N;i++){float h=map(o+d*t);if(h<.0035)return t;t+=h*STEP;if(t>b.y)return -1.;}
 return -1.;}
float vis(vec3 o,vec3 d){bool w=gWat;gGl=false;gWat=false;float t=march(o,d,90);gGl=true;gWat=w;if(t<0.&&GLS>.5){gWat=true;t=march(o,d,90);gWat=w;return t<0.?1.:.58;}return t<0.?1.:0.;}
vec3 floorC(vec3 p){return FLOORC;}
void main(){
 gWat=true;gGl=true;gs=pcg(uint(gl_FragCoord.x)+pcg(uint(gl_FragCoord.y)+pcg(uint(uN)+99u)));
 vec2 j=vec2(rnd()+rnd(),rnd()+rnd())-1.; // tent filter
 vec2 uv=((gl_FragCoord.xy+j*.8)/uRes*2.-1.)*uHalf;
 float el=ELEV*PI/180.;vec3 fw=-vec3(0,sin(el),cos(el)),rt=vec3(1,0,0),up=cross(rt,fw);
 vec3 o=uTarget-fw*110.,d=normalize(fw*110.+rt*uv.x+up*uv.y);
 vec3 T=vec3(1),L=vec3(0);float al=1.;bool prim=true;bool inW=false;float thin=0.;
 for(int b=0;b<BOUNCES;b++){
  float t=-1.;bool sub=false;
  if(inW){ // inside clear liquid: walk to its skin or to whatever lies in it
   gWat=false;t=.02;for(int i=0;i<70;i++){vec3 q=o+d*t;float w=-liquid(q),k=map(q);if(w<.003)break;if(k<.0035){sub=true;break;}t+=min(w,k)*.85;}
   T*=exp(-LIQABS*t);vec3 p=o+d*t;
   if(!sub){vec2 e=vec2(1,-1)*.01;
   vec3 n=normalize(e.xyy*liquid(p+e.xyy)+e.yyx*liquid(p+e.yyx)+e.yxy*liquid(p+e.yxy)+e.xxx*liquid(p+e.xxx));
   vec3 r=refract(d,-n,1.33);if(dot(r,r)<.5||rnd()<.03){d=reflect(d,-n);o=p-n*.01;}else{d=r;o=p+n*.012;inW=false;gWat=true;}
   continue;}inW=false;}
  if(!sub)t=march(o,d,170);float tf=!sub&&o.y>0.&&d.y<0.?-o.y/d.y:-1.;
  if(t<0.||(tf>0.&&tf<t)){
   if(prim){
    if(tf>0.){vec3 p=o+d*tf;p.y=.004;float fade=smoothstep(1.,.86,max(abs(uv.x)/uHalf.x,abs(uv.y)/uHalf.y));
     float wk=KD.y*KE*16.,ws=1.25;float V;
     if(rnd()<wk/(wk+ws))V=vis(p,keyD(seq(0)));else V=vis(p,cosD(vec3(0,1,0),seq(1)));
     float bg=thin>0.?mix(1.,BGA,thin):1.; // liquid and thick glass show some refracted leaf
     al=(1.-V)*fade*.88;al=1.-(1.-al)*dot(T,vec3(.333))*bg;L+=T*(1.-bg)*UNDERC*(.35+.65*V)*1.1;}
    else al=0.;
   }else if(tf>0.){vec3 p=o+d*tf;p.y=.004;vec3 kd=keyD(vec2(rnd(),rnd()));float v=vis(p,kd);
     vec3 sd=cosD(vec3(0,1,0),vec2(rnd(),rnd()));vec3 fc=floorC(p);if(!diffLast)fc=mix(fc,vec3(.135,.125,.105),.62);L+=T*fc*(KC*KE/PI*KD.y*v+vis(p,sd)*env(sd,false));}
   else L+=T*min(env(d,b>0&&!DIFFLAST),vec3(24.));
   break;}
  vec3 p=o+d*t;map(p);float m=gM,a=gA;vec3 n=nor(p,m);if(dot(n,d)>0.)n=normalize(n-d*dot(n,d)*1.02);
  Mat M=getMat(p,n,m,a);
  float nv=abs(dot(n,d));float fr=M.f0+(max(1.-M.ro,M.f0)-M.f0)*pow(1.-nv,5.);
  if(M.gl>1.5){float ff=.02+.98*pow(1.-nv,5.);if(rnd()<ff){d=reflect(d,n);o=p+n*.012;prim=false;continue;}
   d=refract(d,n,1./1.33);o=p-n*.012;inW=true;thin=1.;continue;}
  if(M.gl>.5){float ff=min(1.,2.*(.04+.96*pow(1.-nv,5.)));
   if(rnd()<ff){d=reflect(d,n);o=p+n*.012;prim=false;diffLast=false;continue;}
   T*=M.c;float s=.03;for(int i=0;i<14;i++){vec3 q=p+d*s;float h=map(q);if(h>.006)break;s+=max(-h,.03);}
   T*=mix(vec3(1),vec3(.80,.90,.86),sat(s*.55));thin=max(thin,sat(s*.45));o=p+d*s;continue;}
  prim=false;
  float ps=mix(fr,1.,M.me);
  if(rnd()<ps){vec2 u=vec2(rnd(),rnd());float al2=M.ro*M.ro;float ct=sqrt((1.-u.x)/(1.+(al2*al2-1.)*u.x)),st=sqrt(max(0.,1.-ct*ct));vec3 tt,bb;basis(n,tt,bb);
   vec3 h=normalize((tt*cos(6.2831853*u.y)+bb*sin(6.2831853*u.y))*st+n*ct);vec3 r=reflect(d,h);if(dot(r,n)<=0.)r=reflect(d,n);
   if(M.me>.5)T*=M.c+(1.-M.c)*pow(1.-nv,5.);d=r;o=p+n*.012;diffLast=false;continue;}
  T*=M.c;
  if(M.tl>0.&&rnd()<M.tl){n=-n;p+=n*.07;}
  else if(M.ss>0.){vec3 tt,bb;basis(n,tt,bb);float u=rnd()*.95;float r=-M.ss*log(1.-u);float an=6.2831853*rnd();
   vec3 s=M.ss*vec3(1.45,1.,.68);vec3 w=exp(-r/s+r/M.ss)*M.ss/s;
   vec3 q=p+(tt*cos(an)+bb*sin(an))*r+n*M.ss*1.4;float tt2=0.;bool hit=false;
   if(map(q)>.01){for(int i=0;i<24;i++){float h=map(q-n*tt2);if(h<.006){hit=true;break;}tt2+=h*.9;if(tt2>M.ss*4.)break;}}
   if(hit){vec3 p2=q-n*tt2;map(p2);if(abs(gM-m)<.5){p=p2;n=norS(p,.04);T*=min(w,vec3(2.));}}}
  o=p+n*.014;
  vec2 u=b==0?seq(0):vec2(rnd(),rnd());vec3 kd=keyD(u);float c=dot(n,kd);
  if(c>0.)L+=T*KC*KE/PI*c*vis(o,kd);
  d=cosD(n,b==0?seq(1):vec2(rnd(),rnd()));diffLast=true;
  if(b>1){float q=max(T.x,max(T.y,T.z));if(rnd()>q)break;T/=q;}
 }
 if(any(isnan(L))||any(isinf(L)))L=vec3(0);
 O=vec4(min(L,vec3(9.)),al);
}`;
const TONE = String.raw`#version 300 es
precision highp float;uniform sampler2D T;uniform float uN,uExpo;out vec4 O;
vec3 film(vec3 x){x=max(x,0.);return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
void main(){vec4 c=texelFetch(T,ivec2(gl_FragCoord.xy),0)/uN;float a=clamp(c.a,0.,1.);vec3 r=a>.002?c.rgb/a:vec3(0);
 r=film(r*uExpo);r=mix(r,r*r*(3.-2.*r),.18);r=mix(vec3(dot(r,vec3(.3,.59,.11))),r,1.10);r=pow(clamp(r,0.,1.),vec3(1./2.2));O=vec4(r,a);}`;
function buildShader(D){
 let s=CORE.replace('//DISH//',()=>(D.lib||'')+'\n'+(D.liquid?`float liquid(vec3 p){${D.liquid}}`:'float liquid(vec3 p){return 1.;}')+
  `\nvoid scene(vec3 p){${D.scene}}\nvoid coat(vec3 p,vec3 n,float m,float a,inout Mat M){${D.coat||''}}\nvoid dishMat(vec3 p,vec3 n,float m,float a,inout Mat M){${D.mat||''}}\nfloat bump(vec3 p,float m){${D.bump||''}return 0.;}`);
 return s.replace('void main(){','bool diffLast=false;\nvoid main(){').replace('!DIFFLAST','!diffLast')
  .replace(/STEP/g,(D.step||.85).toFixed(3)).replace(/BOUNCES/g,D.bounces||6).replace(/LIQABS/g,D.liqabs||'vec3(.03,.012,.010)')
  .replace('GLS>',(D.glass?'1.':'0.')+'>').replace('BGA',f2(D.bga||.55)).replace('UNDERC',D.under||'vec3(.085,.17,.05)').replace('ELEV',f2(D.el||55)).replace('FLOORC',D.floor||'vec3(.060,.125,.028)');}
const f2=x=>(+x).toFixed(4);
let gl,cv;
function init(){cv=document.createElement('canvas');gl=cv.getContext('webgl2',{powerPreference:'high-performance',antialias:false,preserveDrawingBuffer:true,premultipliedAlpha:false});
 if(!gl)throw Error('no webgl2');if(!gl.getExtension('EXT_color_buffer_float')||!gl.getExtension('EXT_float_blend'))throw Error('no float blend');
 const e=gl.getExtension('WEBGL_debug_renderer_info');return e?gl.getParameter(e.UNMASKED_RENDERER_WEBGL):'?';}
function prog(fs){const p=gl.createProgram();for(const[t,s]of[[gl.VERTEX_SHADER,`#version 300 es
void main(){vec2 v=vec2(gl_VertexID&1,gl_VertexID>>1)*4.-1.;gl_Position=vec4(v,0,1);}`],[gl.FRAGMENT_SHADER,fs]]){const h=gl.createShader(t);gl.shaderSource(h,s);gl.compileShader(h);
  if(!gl.getShaderParameter(h,gl.COMPILE_STATUS)){const l=gl.getShaderInfoLog(h)||('no log, context lost='+gl.isContextLost());const L=s.split('\n');throw Error(l.slice(0,900)+'\n'+[...l.matchAll(/0:(\d+)/g)].slice(0,3).map(m=>m[1]+': '+(L[m[1]-1]||'').slice(0,300)).join('\n'));}gl.attachShader(p,h);}
 gl.linkProgram(p);if(!gl.getProgramParameter(p,gl.LINK_STATUS))throw Error('link '+gl.getProgramInfoLog(p));return p;}
async function render(id,o={}){
 if(!gl)init();const D=DISHES[id];if(!D)throw Error('unknown '+id);
 const W=o.w||D.w||384,H=o.h||D.h||384,N=o.spp||D.spp||400;cv.width=W;cv.height=H;
 const t0=performance.now();const p=prog(D.raw||buildShader(D)),q=prog(TONE);const tc=performance.now()-t0;
 const tx=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,tx);gl.texStorage2D(gl.TEXTURE_2D,1,gl.RGBA32F,W,H);
 gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.NEAREST);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.NEAREST);
 const fb=gl.createFramebuffer();gl.bindFramebuffer(gl.FRAMEBUFFER,fb);gl.framebufferTexture2D(gl.FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,tx,0);
 gl.viewport(0,0,W,H);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT);gl.useProgram(p);gl.enable(gl.BLEND);gl.blendFunc(gl.ONE,gl.ONE);
 const u=(p,n)=>gl.getUniformLocation(p,n);const hw=D.half||9.3;
 gl.uniform2f(u(p,'uRes'),W,H);gl.uniform2f(u(p,'uHalf'),hw,hw*H/W);gl.uniform3f(u(p,'uTarget'),...(D.target||[0,1,0]));gl.uniform3f(u(p,'uBound'),...(D.bound||[9.2,5,9.2]));
 const tile=o.tile||D.tile||192,px=new Float32Array(4);gl.enable(gl.SCISSOR_TEST);const un=u(p,'uN');
 for(let n=0;n<N;n++){gl.uniform1i(un,n);for(let y=0;y<H;y+=tile)for(let x=0;x<W;x+=tile){gl.scissor(x,y,tile,tile);gl.drawArrays(gl.TRIANGLES,0,3);gl.flush();}
  if(n%2==0){gl.readPixels(0,0,1,1,gl.RGBA,gl.FLOAT,px);await new Promise(r=>setTimeout(r,2));}}
 gl.disable(gl.SCISSOR_TEST);gl.disable(gl.BLEND);gl.bindFramebuffer(gl.FRAMEBUFFER,null);gl.useProgram(q);gl.uniform1f(u(q,'uN'),N);gl.uniform1f(u(q,'uExpo'),D.expo||.43);gl.drawArrays(gl.TRIANGLES,0,3);
 const b=new Uint8Array(W*H*4);gl.readPixels(0,0,W,H,gl.RGBA,gl.UNSIGNED_BYTE,b);const err=gl.getError();
 gl.deleteTexture(tx);gl.deleteFramebuffer(fb);gl.deleteProgram(p);gl.deleteProgram(q);
 const c2=document.createElement('canvas');c2.width=W;c2.height=H;const im=new ImageData(W,H);for(let y=0;y<H;y++)im.data.set(b.subarray((H-1-y)*W*4,(H-y)*W*4),y*W*4);
 c2.getContext('2d').putImageData(im,0,0);return{url:c2.toDataURL('image/png'),compile:Math.round(tc),ms:Math.round(performance.now()-t0),err};}
