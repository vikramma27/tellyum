// The table, the leaf and the day. One WebGL2 canvas; the page's own scrolling is the clock.
// Everything here was written for this page; the pictures come from Tellyum's own food studio.
(function () {
'use strict';
var root = document.documentElement;
if (!root.classList.contains('live')) return;
var $ = function (s) { return document.querySelector(s); }, all = function (s, r) { return [].slice.call((r || document).querySelectorAll(s)); };
var cv = $('#table'), gl = cv.getContext('webgl2', { alpha: false, antialias: true, powerPreference: 'high-performance' });
function giveUp() { root.classList.remove('live', 'lit'); all('.say').forEach(function (e) { e.style.opacity = ''; }); }
if (!gl) return giveUp();
cv.addEventListener('webglcontextlost', function (e) { e.preventDefault(); dead = true; giveUp(); });
var dead = false, PLATE = location.hash.slice(0, 6) === '#plate'; // #plate: no room left for words, used to make the still pictures

// ---------- shaders ----------
var LIGHT = `#version 300 es
precision highp float;
uniform vec3 uSun,uAmb,uEye,uFog;uniform vec4 uGobo,uLamp,uShade;uniform vec2 uRes;uniform float uT,uExpo,uLampI,uWake;
out vec4 O;
float h1(vec2 p){p=fract(p*vec2(.1031,.1030));p+=dot(p,p.yx+33.33);return fract((p.x+p.y)*p.x*13.7);}
float n2(vec2 p){vec2 i=floor(p),f=p-i;f=f*f*(3.-2.*f);return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+1.),f.x),f.y);}
// Light through a barred window, with a palm frond moving in front of it.
float gobo(vec2 p){float s=uGobo.z;vec2 q=p-uGobo.xy;q=mat2(.866,-.5,.5,.866)*q;q.x+=q.y*.25;
 vec2 a=abs(q);float w=smoothstep(62.+s,62.-s,a.x)*smoothstep(44.+s,44.-s,a.y);
 float bx=abs(fract(q.x/31.+.5)-.5)*31.;float by=abs(q.y);w*=smoothstep(1.6-s*.3,1.8+s*.9,bx)*smoothstep(1.6-s*.3,1.8+s*.9,by);
 float sw=sin(uT*.55)*2.2+sin(uT*1.3+1.)*.8;vec2 r=mat2(.6,.8,-.8,.6)*(q+vec2(sw,sw*.6)-vec2(26.,-30.));
 float sp=.0042*r.x*r.x,d=r.y-sp,ad=abs(d);float k=abs(fract((r.x+ad*.9+sin(r.x*.2)*.6)/7.)-.5)*7.;float lf=smoothstep(2.6-ad*.055+s*.45,2.6-ad*.055-s*.45,k)*smoothstep(47.,30.,ad)*smoothstep(-70.,-40.,r.x);lf=max(lf,smoothstep(1.+s*.4,0.,ad));
 return mix(1.,w*(1.-.86*lf),uGobo.w);}
vec3 lampAt(vec3 p,vec3 n){vec3 l=uLamp.xyz-p;float d2=dot(l,l);float nd=dot(n,l)/sqrt(d2);return vec3(1.,.50,.17)*uLamp.w*uLampI*max(.25+.75*nd,0.)/(1.+d2*.0017);}
vec3 done(vec3 c){vec2 q=gl_FragCoord.xy/uRes*2.-1.;
 c*=1.-min(abs(uShade.x)*smoothstep(-.22,.24,q.x*sign(uShade.x)),1.);c*=1.-uShade.z*(1.-smoothstep(uShade.y-.26,uShade.y+.10,q.y));c*=1.-uShade.w*(1.-smoothstep(.1,1.1,length(q*vec2(.9,1.25))));
 c*=1.-.42*smoothstep(.55,1.75,length(q));c*=mix(1.,.22,smoothstep(.62,.98,q.y));c*=uExpo*uWake;c=mix(c,1.-exp(-c*1.25),.55);c=sqrt(max(c,0.));
 return c+(h1(gl_FragCoord.xy+fract(uT)*61.)-.5)*.018;}
`;
var VS0 = '#version 300 es\nprecision highp float;uniform mat4 uM;';
var P = {};
function prog(name, vs, fs) {
  var p = gl.createProgram();
  [[gl.VERTEX_SHADER, VS0 + vs], [gl.FRAGMENT_SHADER, LIGHT + fs]].forEach(function (x) { var s = gl.createShader(x[0]); gl.shaderSource(s, x[1]); gl.compileShader(s); gl.attachShader(p, s); p['s' + x[0]] = s; });
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(name + ': ' + gl.getProgramInfoLog(p) + gl.getShaderInfoLog(p['s' + gl.VERTEX_SHADER]) + gl.getShaderInfoLog(p['s' + gl.FRAGMENT_SHADER]));
  var u = {}, n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); for (var i = 0; i < n; i++) { var a = gl.getActiveUniform(p, i).name.replace('[0]', ''); u[a] = gl.getUniformLocation(p, a); }
  P[name] = { p: p, u: u };
}
// Flat things on the table: the wood itself, sheets of paper, soft shadows.
var FLAT_VS = `uniform vec4 uBox;uniform vec3 uRot;in vec2 a;out vec2 vP,vC;void main(){vC=a;vec2 q=a*uBox.zw;float c=cos(uRot.x),s=sin(uRot.x);q=mat2(c,-s,s,c)*q;vP=q+uBox.xy;float y=uRot.y;gl_Position=uM*vec4(vP.x,y,vP.y,1);}`;
var LEAF_VS = `uniform float uRoll,uFold,uT;uniform vec4 uHit[4];in vec2 a;out vec2 vP,vC;out vec3 vN,vW;out float vF;
const float PI=3.14159265;
void main(){vC=a;vec2 q=vec2(a.x*45.6,a.y*26.6);vP=q;vec3 n=vec3(0,1,0);vec3 p=vec3(q.x,.5,q.y);vF=1.;
 float e=abs(q.y)/24.;p.y+=.35*sin(q.x*.21+q.y*.1)+.8*e*e*sin(q.x*.13+uT*.5)*.6;n.x-=.05*cos(q.x*.21+q.y*.1);
 for(int i=0;i<4;i++){float d=distance(q,uHit[i].xy),w=uHit[i].z;if(uHit[i].w>0.){float g=uHit[i].w*exp(-w*3.4)*exp(-pow((d-w*46.)*.10,2.));p.y+=g*cos((d-w*46.)*.42)*1.1;vec2 r=(q-uHit[i].xy)/max(d,.01);n.xz+=r*g*sin((d-w*46.)*.42)*.42;}}
 if(q.y<0.&&uFold>0.){float D=-q.y,R=3.1,st=D/14.,y=0.,z=0.,an=0.;for(int i=0;i<14;i++){float t=(float(i)+.5)*st;an=uFold*smoothstep(0.,R*2.6,t)-.75*sin(uFold)*pow(t/24.,1.5);y+=sin(an)*st;z-=cos(an)*st;}
  p.y+=y;p.z=z;p.y=max(p.y,.4)+.5*sin(uFold*.5)*sin(q.x*.27)*smoothstep(4.,20.,D);n=normalize(vec3(n.x,cos(an),sin(an)));vF=0.;}
 float t=q.x-uRoll;if(t>0.){float th=.55,rest=max(45.6-uRoll,0.),ro=sqrt(1.7+th*rest/PI),r=sqrt(max(ro*ro-th*t/PI,.02)),an=2.*PI/th*(ro-r);p.x=uRoll+r*sin(an);p.y=.5+ro-r*cos(an);n=vec3(-sin(an),cos(an),0.);vF=0.;}
 vN=n;vW=p;gl_Position=uM*vec4(p,1);}`;
var VEIN = `float vs(vec2 q){float z=abs(q.y);return q.x+.20*z+.0065*z*z;}`;
prog('flat', FLAT_VS, `uniform sampler2D uTex;uniform float uKind,uFocus,uAir;uniform vec4 uBand;in vec2 vP,vC;
void main(){vec3 w=vec3(vP.x,0.,vP.y);
 if(uKind==1.){float r=length(vC);O=vec4(0,0,0,uAir*exp(-r*r*2.6)*smoothstep(1.,.75,r));return;}
 if(uKind==3.){vec2 b=abs(vC);float e=smoothstep(1.,.62,b.x)*smoothstep(1.,.70,b.y);O=vec4(0,0,0,uAir*e);return;}
 float g=gobo(vP);vec3 n=vec3(0,1,0);vec3 V=normalize(uEye-w);
 if(uKind==0.){float far=abs(distance(uEye,w)-uFocus)/uFocus;vec3 c=texture(uTex,vP/70.,clamp(far*3.2-.5,0.,3.)).rgb;c*=c;float grain=c.r*9.;c*=1.55;
  vec3 L=normalize(vec3(-.55,.6,-.62));float s=pow(max(dot(normalize(L+V),n),0.),26.);vec3 col=c*(uAmb+uSun*g*1.15+lampAt(w,n))+uSun*g*s*(.05+.10*grain);
  vec3 l=normalize(uLamp.xyz-w);col+=lampAt(w,n)*pow(max(dot(normalize(l+V),n),0.),40.)*(.02+.07*grain);col=mix(col,uFog,smoothstep(150.,330.,distance(uEye,w)));O=vec4(done(col),1);return;}
 vec2 uv=vC*.5+.5;vec3 c=texture(uTex,uv).rgb;c*=c;float in_=step(uBand.x,uv.y)*step(uv.y,uBand.y);c*=mix(vec3(1),vec3(1.,.80,.30),in_*uBand.z*.75);float curl=smoothstep(.55,1.,vC.x)*.10-smoothstep(.6,1.,-vC.y)*.12;
 O=vec4(done(c*(uAmb*1.1+uSun*g*.9+lampAt(w,n))*(.86+curl)),1);}`);
prog('leaf', LEAF_VS, `uniform sampler2D uTex;uniform float uPass;in vec2 vP,vC;in vec3 vN,vW;in float vF;` + VEIN + `
void main(){vec4 t=texture(uTex,vC*.5+.5,-.35);float mx=max(t.r,max(t.g,t.b));
 if(uPass==0.){if(t.a>.97||vF<.5)discard;O=vec4(0,0,0,t.a*.9*step(mx,.05));return;}
 float cut=smoothstep(.35,.75,t.a)*smoothstep(.02,.09,mx);if(uPass==2.&&vP.y>.0)discard;if(cut<.5)discard;
 vec3 c=t.rgb/max(t.a,.5);c*=c;vec3 V=normalize(uEye-vW),n=normalize(vN);bool under=dot(n,V)<0.;
 float s=vs(vP),fw=fwidth(s*21.),fa=smoothstep(2.4,.8,fw),fb=smoothstep(2.4,.8,fwidth(s*5.6)),rib=smoothstep(.35,.9,abs(vP.y));
 float bx=rib*(cos(s*21.)*.07*fa+cos(s*5.6)*.055*fb+(n2(vec2(s*.35,vP.y*.05))-.5)*.34);
 if(under){n=-n;float l=dot(c,vec3(.3,.6,.1));c=mix(c,vec3(.20,.34,.085)*(.55+4.2*l),.72);bx*=1.6;c*=1.+.22*rib*cos(s*5.6)*fb;c=mix(c,vec3(.42,.50,.16),(1.-rib)*.8);}
 else{c*=1.+.16*rib*cos(s*21.)*fa;}
 vec3 m=normalize(n+vec3(bx,0,sign(vP.y)*bx*.35));float g=gobo(vW.xz+vec2(.5,.5)*vW.y);
 vec3 L=normalize(vec3(-.55,.6,-.62));float nl=max(dot(m,L),0.)/.6;float s1=pow(max(dot(normalize(L+V),m),0.),under?14.:46.);
 float ao=vW.y>1.2?1.:1.;vec3 lm=lampAt(vW,m);vec3 col=c*(uAmb*(.55+.45*m.y)+uSun*g*(.25+.75*nl)*1.05+lm);
 col+=uSun*g*s1*(under?.07:.24)+uAmb*pow(1.-max(dot(n,V),0.),3.)*.10;vec3 l=normalize(uLamp.xyz-vW);col+=lm*pow(max(dot(normalize(l+V),m),0.),50.)*.55;
 if(!under)col+=c*vec3(.7,1.,.2)*uSun*g*max(-dot(n,L),0.)*.8;
 O=vec4(done(col),1);}`);
prog('dish', `uniform vec3 uAt,uRight,uUp;uniform vec4 uS;in vec2 a;out vec2 vC,vG;void main(){vC=a;vec2 q=a;float c=cos(uS.w),s=sin(uS.w);q=mat2(c,-s,s,c)*q;q*=uS.x*uS.yz;q.y-=uS.x*(1.-uS.z)*.45;vG=uAt.xz+vec2(q.x*uRight.x-q.y*uUp.x*0.,-q.y*.8)+uRight.xz*0.;gl_Position=uM*vec4(uAt+vec3(0,1,0)+uRight*q.x+uUp*q.y,1);}`,
 `uniform sampler2D uTex;uniform vec4 uD;uniform vec3 uAt;in vec2 vC,vG;
void main(){vec2 uv=vec2(vC.x,-vC.y)*.5+.5;vec4 t=texture(uTex,uv,uD.w);if(t.a<.004)discard;vec3 c=t.rgb/max(t.a,.003);float mx=max(c.r,max(c.g,c.b));
 float sh=(1.-smoothstep(.03,.12,mx))*smoothstep(1.,.93,t.a);float a=t.a*mix(1.,1.-uD.x,sh);c*=c;
 vec2 ld=uLamp.xz-uAt.xz;float side=1.+.55*dot(normalize(ld+.001),vec2(vC.x,-vC.y));
 vec3 lt=uAmb+uSun*gobo(vG)*1.0+lampAt(vec3(uAt.x,1.5,uAt.z),vec3(0,1,0))*side*1.05*mix(.30,1.,smoothstep(3.,14.,distance(uAt.xz,uLamp.xz)));
 vec3 col=c*lt*1.12*(1.-.0*sh);float g=uD.y;if(g>0.){float l=dot(c,vec3(.3,.6,.1));vec3 gh=mix(c,vec3(.95,.90,.66)*(.12+.9*l),.45)*(.35+.75*lt);col=mix(col,gh,g);a*=mix(1.,(1.-sh)*(.46+.07*sin(uT*2.)),g);}
 a*=uD.z;O=vec4(done(col)*a,a);}`);
prog('glow', `uniform vec3 uAt,uRight,uUp;uniform vec4 uS;in vec2 a;out vec2 vC;void main(){vC=a;gl_Position=uM*vec4(uAt+uRight*a.x*uS.x+uUp*a.y*uS.y,1);}`,
 `uniform float uKind,uAir;in vec2 vC;
void main(){vec2 q=vC;if(uKind==0.){ // flame
  float y=q.y*.5+.5;float w=(n2(vec2(uT*2.1,y*1.6-uT*2.))-.5)*.42*y*y;q.x+=w;float r=.36*sqrt(max(y-.06,0.))*pow(max(1.-y,0.),.75)*3.1;float d=(1.-smoothstep(r*.55,r,abs(q.x)))*step(.06,y);
  vec3 c=mix(vec3(1.,.42,.06),vec3(1.,.86,.48),(1.-smoothstep(0.,r*.9,abs(q.x)))*(1.-smoothstep(.45,1.,y)));c=mix(vec3(.25,.25,.6),c,smoothstep(.05,.2,y));O=vec4(c*d*uAir,d*uAir*.5);}
 else if(uKind==1.){float r=length(q);float g=pow(max(1.-r,0.),2.6);O=vec4(vec3(1.,.50,.16)*g*uAir*.62,0);}
 else{ // steam, smoke
  float y=q.y*.5+.5;float x=q.x+sin(y*4.+uT*.8)*.22*y;float n=n2(vec2(x*2.6,y*2.8-uT*.55))*.6+n2(vec2(x*6.,y*6.-uT*.95))*.4;float m=smoothstep(.95,.1,abs(x)/(.45+.5*y))*smoothstep(0.,.18,y)*smoothstep(1.,.35,y);float a=smoothstep(.42,.85,n)*m*uAir;vec3 c=min(uAmb*1.1+uSun*.75+lampAt(vec3(uLamp.x+22.,2.,uLamp.z),vec3(0,1,0)),vec3(1.));O=vec4(sqrt(c)*uExpo*uWake*a,a*.5);}
}`);
prog('mote', `uniform float uT,uPx;in vec2 a;out float vA;out vec2 vP;void main(){float i=float(gl_VertexID);vec3 p=vec3(fract(sin(i*12.98)*4375.5)*150.-75.,fract(sin(i*78.23)*917.3)*40.+2.,fract(sin(i*37.7)*7919.1)*110.-55.);p.x+=mod(uT*(.6+.5*sin(i)),30.)+sin(uT*.3+i)*4.+a.x*0.;p.y+=sin(uT*.21+i*2.)*4.;p.z+=cos(uT*.17+i)*5.;vP=p.xz+p.y*vec2(.6,.6);vA=.5+.5*sin(uT*.8+i*3.);gl_Position=uM*vec4(p,1);gl_PointSize=uPx*(1.2+2.2*fract(sin(i*5.1)*99.))*90./gl_Position.w;}`,
 `in float vA;in vec2 vP;void main(){float r=length(gl_PointCoord*2.-1.);float a=smoothstep(1.,0.,r)*vA*gobo(vP)*.5;O=vec4(uSun*a*uExpo*uWake*.55,0);}`);

// ---------- shapes ----------
function vao(name, data, idx) {
  var v = gl.createVertexArray(); gl.bindVertexArray(v); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(data), gl.STATIC_DRAW);
  if (idx) { gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, new Uint16Array(idx), gl.STATIC_DRAW); }
  Object.keys(P).forEach(function (k) { var l = gl.getAttribLocation(P[k].p, 'a'); if (l >= 0) { gl.enableVertexAttribArray(l); gl.vertexAttribPointer(l, 2, gl.FLOAT, false, 0, 0); } });
  return { v: v, n: idx ? idx.length : data.length / 2 };
}
var quad = vao('q', [-1, -1, 1, -1, -1, 1, 1, 1]);
var grid = (function () { var X = 260, Z = 46, d = [], ix = [], i, j; for (j = 0; j <= Z; j++) for (i = 0; i <= X; i++) d.push(i / X * 2 - 1, j / Z * 2 - 1); for (j = 0; j < Z; j++) for (i = 0; i < X; i++) { var k = j * (X + 1) + i; ix.push(k, k + 1, k + X + 1, k + 1, k + X + 2, k + X + 1); } return vao('g', d, ix); })();
gl.bindVertexArray(null);

// ---------- pictures ----------
var tex = {}, aniso = gl.getExtension('EXT_texture_filter_anisotropic');
function upload(name, img, opt) {
  var t = gl.createTexture(); gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, !opt || !opt.rgb);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img); gl.generateMipmap(gl.TEXTURE_2D);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR); var w = opt && opt.rep ? gl.MIRRORED_REPEAT : gl.CLAMP_TO_EDGE; gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, w); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, w);
  if (aniso && opt && opt.flat) gl.texParameterf(gl.TEXTURE_2D, aniso.TEXTURE_MAX_ANISOTROPY_EXT, Math.min(8, gl.getParameter(aniso.MAX_TEXTURE_MAX_ANISOTROPY_EXT))); tex[name] = t;
}
var asked = {};
function load(name, opt, file) { return asked[name] || (asked[name] = new Promise(function (ok, no) { var i = new Image(); i.onload = function () { (i.decode ? i.decode() : Promise.resolve()).catch(function () {}).then(function () { if (!dead) upload(name, i, opt); ok(); }); }; i.onerror = no; i.src = 'assets/' + (file || name) + '.webp'; })); }
var small = Math.min(screen.width, screen.height) < 700 && (window.devicePixelRatio || 1) * Math.max(innerWidth, 1) < 1500;

// ---------- small helpers ----------
function mix(a, b, t) { return a + (b - a) * t; } function clamp(x, a, b) { return x < a ? a : x > b ? b : x; } function sm(a, b, x) { x = clamp((x - a) / (b - a), 0, 1); return x * x * (3 - 2 * x); }
function mixA(a, b, t) { return a.map(function (v, i) { return mix(v, b[i], t); }); }
function track(keys, p) { var i = 0; while (i < keys.length - 2 && p > keys[i + 1][0]) i++; var a = keys[i], b = keys[i + 1], t = sm(a[0], b[0], p), o = []; for (var k = 1; k < a.length; k++) o.push(Array.isArray(a[k]) ? mixA(a[k], b[k], t) : mix(a[k], b[k], t)); return o; }

// ---------- the day ----------
var secs = all('main > section'), tops = [], hts = [], vh = 1, W = 1, H = 1;
function at(i, f) { return i + f * hold[i]; } // f: how far through the time the words stand still
var hold = secs.map(function () { return .5; });

// Camera: [moment, [x, z, visible height in cm, elevation, turn, shift x, shift y]]. The first set is for wide windows, the second (visible width) for tall ones.
var CAM_W, CAM_T, SUN, DAY, TOP = secs.map(function () { return 0; });
var NEED = [34, 72, 27, 34, 36, 38, 42, 38, 48, 78, 42, 0, 46, 60], NEED_W = { 1: 46, 9: 62, 12: 48, 13: 60 }; // cm of table that must be seen
function plan() {
  CAM_W = [
    [0, [-24, 1, 50, 34, -.42, .02, .16]], [at(0, 1), [-18, 0, 62, 42, -.25, .03, .18]],
    [1, [2, 2, 86, 50, 0, 0, .20]], [at(1, 1), [0, 0, 80, 62, 0, 0, .22]],
    [2, [-24, 0, 50, 52, .10, .36, .02]], [at(2, 1), [-25, 0, 40, 47, .02, .36, .0]],
    [3, [-32, 17, 42, 42, -.16, -.34, -.08]], [at(3, 1), [-33, 18, 36, 38, -.28, -.34, -.06]],
    [4, [10, 0, 62, 50, .10, .38, -.10]], [at(4, 1), [9, 0, 48, 54, 0, .40, 0]],
    [5, [8, 2, 46, 36, -.30, -.34, -.04]], [at(5, 1), [10, 0, 42, 33, .16, -.34, -.06]],
    [6, [20, 24, 84, 62, 0, .36, .04]], [at(6, .55), [22, 28, 66, 64, 0, .38, .02]], [at(6, 1), [25, 18, 78, 60, 0, .38, -.02]],
    [7, [30, 14, 62, 44, .15, -.36, -.04]], [at(7, 1), [30, 17, 48, 38, .0, -.36, -.02]],
    [8, [32, 10, 54, 46, -.12, .38, -.02]], [at(8, 1), [32, 11, 50, 44, 0, .38, 0]],
    [9, [3, 4, 96, 60, 0, 0, .20]], [at(9, 1), [0, 3, 90, 62, 0, 0, .27]],
    [10, [4, 6, 108, 58, .1, .36, .02]], [at(10, 1), [6, 10, 104, 50, .20, .38, .0]],
    [11, [0, 12, 80, 48, .2, 0, 0]], [at(11, 1), [4, 14, 74, 46, .1, 0, 0]],
    [12, [2, 0, 100, 54, 0, 0, .34]], [at(12, 1), [0, 0, 98, 60, 0, 0, .40]],
    [13, [0, 0, 104, 48, -.12, 0, .30]], [14, [0, 0, 104, 48, -.12, 0, .30]]
  ];
  CAM_T = [
    [0, [-27, 0, 42, 36, -.62, .05, .30]], [at(0, 1), [-20, 0, 50, 44, -.2, 0, .32]],
    [1, [0, 0, 64, 52, 1.2, 0, .30]], [at(1, 1), [0, 0, 62, 56, 1.5708, 0, .30]],
    [2, [-24, 0, 42, 52, .5, 0, .34]], [at(2, 1), [-25.5, -1, 31, 50, 0, 0, .40]],
    [3, [-32, 17, 36, 44, -.1, 0, .32]], [at(3, 1), [-34, 21, 27, 40, -.2, 0, .34]],
    [4, [8, 0, 50, 52, .1, 0, .44]], [at(4, 1), [7.5, 0, 45, 54, 0, 0, .52]],
    [5, [8, 0, 42, 42, -.3, 0, .36]], [at(5, 1), [9, 0, 40, 40, .12, 0, .38]],
    [6, [20, 30, 50, 60, 0, 0, .36]], [at(6, .55), [20, 34, 44, 62, 0, 0, .38]], [at(6, 1), [25, 8, 50, 58, 0, 0, .40]],
    [7, [30, 14, 46, 48, .15, 0, .36]], [at(7, 1), [32, 21, 34, 42, 0, 0, .34]],
    [8, [31, 6, 44, 50, -.1, 0, .42]], [at(8, 1), [31, 4, 43, 48, 0, 0, .54]],
    [9, [2, 0, 66, 54, 1.0, 0, .30]], [at(9, 1), [0, 0, 62, 58, 1.5708, 0, .28]],
    [10, [0, 4, 72, 56, .8, 0, .34]], [at(10, 1), [2, 10, 100, 50, .25, 0, .50]],
    [11, [0, 12, 74, 48, .2, 0, .1]], [at(11, 1), [4, 14, 66, 46, .1, 0, .1]],
    [12, [2, 0, 66, 50, .8, 0, .40]], [at(12, 1), [0, 0, 94, 58, 0, 0, .48]],
    [13, [0, 0, 100, 50, -.1, 0, .44]], [14, [0, 0, 100, 50, -.1, 0, .44]]
  ];
  // Where words stand at the bottom, the food gets the room above them, whatever the size of the window.
  [CAM_W, CAM_T].forEach(function (cam, t) { cam.forEach(function (k) { var i = Math.min(13, Math.floor(k[0] + 1e-6)), c = k[1], need = t ? NEED[i] : /low/.test(secs[i].className) ? NEED_W[i] : 0; if (!need) return;
    var asp = W / H, vis = t ? c[2] / asp : Math.max(c[2], c[2] * 1.5 / asp), room = Math.max(TOP[i] - 60, 120), m = need / (room / H * vis); if (m > 1) c[2] *= m; c[6] = 1 - 2 * (56 + room / 2) / H; }); });
  // [moment, sunlight, sky light, window: x, z, softness, strength], exposure
  SUN = [
    [0, [2.6, 1.12, .44], [.13, .14, .21], [-32, 2, 3.0, 1], 1.05],
    [1, [2.3, 1.25, .60], [.24, .23, .25], [-12, 0, 2.4, 1], 1.05],
    [2, [1.75, 1.22, .74], [.36, .34, .31], [-14, 0, 2.0, 1], 1.05],
    [3, [1.55, 1.27, .92], [.50, .48, .43], [-20, 14, 1.7, .95], 1.05],
    [4, [1.35, 1.24, 1.06], [.66, .64, .58], [10, 4, 1.6, .75], 1.05],
    [at(5, 1), [1.40, 1.22, .98], [.62, .60, .55], [16, 6, 1.8, .8], 1.05],
    [at(6, .6), [1.6, 1.12, .62], [.52, .46, .40], [26, 20, 2.2, .85], 1.05],
    [6.9, [1.4, .62, .24], [.22, .17, .20], [44, 6, 3.4, 1], 1.0],
    [at(7, .12), [.10, .10, .20], [.030, .034, .060], [40, 0, 4, 1], 1.0],
    [8.7, [.12, .15, .28], [.045, .050, .085], [20, 0, 4, 1], 1.0],
    [at(9, .3), [.62, .84, 1.36], [.13, .17, .29], [2, 0, 2.6, 1], 1.18],
    [at(10, 1), [.42, .60, 1.02], [.085, .11, .20], [-14, 4, 2.6, 1], 1.1],
    [at(11, .3), [.05, .07, .13], [.026, .032, .055], [-24, 0, 4, 1], 1.0],
    [at(11, 1), [.02, .03, .05], [.012, .014, .022], [-30, 0, 4, 1], 1.0],
    [12.0, [1.9, .85, .36], [.13, .14, .20], [-30, 0, 3, 1], 1.0],
    [at(12, .8), [2.2, 1.3, .66], [.40, .37, .34], [-6, 0, 2.2, 1], 1.05],
    [14, [1.7, 1.2, .74], [.42, .40, .36], [2, 0, 2.0, 1], 1.05]
  ];
  DAY = [[0, 345], [1, 370], [2, 450], [3, 560], [4, 780], [5, 805], [6, 950], [at(6, 1), 992], [7, 1130], [8, 1200], [9, 1290], [10, 1350], [11, 1425], [12, 1440 + 350], [14, 1440 + 390]];
}
// What lies on the leaf. up: from here on it waits in the air (or as a pale picture, if planned); on: it is served.
var DISH = [
  ['idli1', -29.5, 2.5, 6.2, [2, .30]], ['idli1', -21.5, 7, 6.2, [2, .40]], ['idli1', -21, -1.8, 6.2, [2, .50]], ['sambar', -28.5, -8.2, 9.3, [2, .68]],
  ['coffee', -35, 23, 9.3, [3, .42]],
  ['rice', 3.5, 8.5, 9.3, [4, .66], [4, -.35]], ['rasam', -3.5, -12.5, 9.3, [4, .70], [4, -.25]], ['poriyal', 7.5, -11, 9.3, [4, .74], [4, -.15]], ['curd', 18.5, -13.5, 9.3, [4, .78], [4, -.05]], ['payasam', 17, 8, 9.3, [4, .82], [4, .05]],
  ['sundal', 29, -12.5, 9.3, [6, .86], [6, .52], 1], ['dosa', 30.5, 5.5, 9.3, [8, .40], [6, .60], 1], ['dosa', 32, 11.5, 9.3, [8, .30], [6, .60], 1], ['vada1', 38.5, -3, 6.2, [8, .52], [6, .68], 1]
].map(function (d, i) { return { t: d[0], x: d[1], z: d[2], s: d[3], on: d[4], up: d[5], plan: d[6], n: i, h: 50, v: 0, a: 0, q: 1, qv: 0, st: 0, g: 0, spin: (i % 2 ? 1 : -1) * .5, steam: /idli|sambar|coffee|rice|rasam|dosa|vada/.test(d[0]) }; });
var guests = [], hits = [[0, 0, 9, 0], [0, 0, 9, 0], [0, 0, 9, 0], [0, 0, 9, 0]], hitN = 0;
var forced = false;

function step(d, want, dt, snap) {
  if (snap) { d.st = want; d.h = want === 2 ? 0 : want === 1 ? (d.plan ? 0 : 13) : 50; d.v = 0; d.a = want ? 1 : 0; d.q = 1; d.qv = 0; d.g = want === 1 && d.plan ? 1 : 0; return; }
  if (want !== d.st) { if (want === 2 && d.st === 0 || want === 2 && d.plan) { d.h = 48; d.v = 0; } if (want === 1 && !d.st) { d.h = d.plan ? 0 : 60; d.v = 0; } d.st = want; }
  var pale = d.plan && want === 1; d.g += ((pale ? 1 : 0) - d.g) * (1 - Math.exp(-dt * (want === 2 ? 60 : 5)));
  if (want === 2) { d.a = Math.min(1, d.a + dt * 7); if (d.h > 0 || d.v) { d.v -= 520 * dt; d.h += d.v * dt; if (d.h <= 0) { d.h = 0; if (d.v < -70) { hits[hitN++ % 4] = [d.x, d.z, 0, clamp(-d.v / 160, .3, 1.35)]; d.qv = -7.5; } d.v = d.v < -70 ? -d.v * .16 : 0; } } }
  else if (want === 1 && !d.plan) { var to = 13 + Math.sin(time * 1.5 + d.n * 1.7) * 1.1; d.v = 0; d.h += (to - d.h) * (1 - Math.exp(-dt * 4)); d.a = Math.min(1, d.a + dt * 2.5); }
  else if (want === 1) { d.h = 0; d.a = Math.min(1, d.a + dt * 1.6); }
  else { d.v = 0; if (d.a > 0) { d.h += dt * 90; d.a = Math.max(0, d.a - dt * 3.2); } }
  d.qv += ((1 - d.q) * 420 - d.qv * 17) * dt; d.q = clamp(d.q + d.qv * dt, .7, 1.25);
}

// ---------- the plan on paper ----------
var LINES = [['Morning, 7:30', '3 idlis, sambar'], ['Mid-morning', 'Coffee, a little sugar'], ['Lunch, 1:00', 'Rice, rasam, beans poriyal, curd'], ['Evening, 4:30', 'Sundal'], ['Night, 8:00', '2 dosas, 1 vada']];
function sheet(title, small) {
  var c = document.createElement('canvas'), k = small ? .4 : 1; c.width = 1000 * k; c.height = 1414 * k; var g = c.getContext('2d'); g.scale(k, k);
  g.fillStyle = '#f3ead6'; g.fillRect(0, 0, 1000, 1414); g.fillStyle = '#2c2015'; g.font = '700 84px Arima'; g.fillText('Diet plan', 90, 160); g.font = '500 44px Catamaran'; g.fillStyle = '#7a5f3c'; g.fillText(title, 92, 232);
  g.fillStyle = '#c9b48c'; g.fillRect(90, 270, 820, 3);
  LINES.forEach(function (l, i) { var y = 365 + i * 172; g.fillStyle = '#17613a'; g.font = '700 46px Catamaran'; g.fillText(l[0], 92, y); g.fillStyle = '#2c2015'; g.font = '500 52px Catamaran'; g.fillText(l[1], 92, y + 66); });
  g.fillStyle = '#7a5f3c'; g.font = '500 38px Catamaran'; g.fillText('An example, made for this page.', 92, 1330); return c;
}

// ---------- matrices ----------
var M = new Float32Array(16), eye = [0, 0, 0], R = [1, 0, 0], U = [0, 1, 0], Fd = [0, 0, -1], focus = 100, FOV = Math.tan(14 * Math.PI / 180);
function camera(c, tall) {
  var asp = W / H, vis = tall ? c[2] / asp : Math.max(c[2], c[2] * 1.5 / asp), e = c[3] * Math.PI / 180, y = c[4], d = vis / 2 / FOV, tx = c[0], tz = c[1];
  eye = [tx + d * Math.sin(y) * Math.cos(e), d * Math.sin(e), tz + d * Math.cos(y) * Math.cos(e)]; Fd = [(tx - eye[0]) / d, -eye[1] / d, (tz - eye[2]) / d]; R = [Math.cos(y), 0, -Math.sin(y)];
  U = [R[1] * Fd[2] - R[2] * Fd[1], R[2] * Fd[0] - R[0] * Fd[2], R[0] * Fd[1] - R[1] * Fd[0]]; focus = d;
  var f = 1 / FOV, sx = PLATE ? 0 : c[5], sy = PLATE ? 0 : c[6], n = 4, fa = 900, A = (fa + n) / (n - fa), B = 2 * fa * n / (n - fa), i;
  // rows of clip = projection (with the picture shifted sideways to make room for the words) times view
  var vx = [R[0], R[1], R[2], -dot(R, eye)], vy = [U[0], U[1], U[2], -dot(U, eye)], vz = [-Fd[0], -Fd[1], -Fd[2], dot(Fd, eye)];
  for (i = 0; i < 4; i++) { M[i * 4] = f / asp * vx[i] - sx * vz[i]; M[i * 4 + 1] = f * vy[i] - sy * vz[i]; M[i * 4 + 2] = A * vz[i] + (i === 3 ? B : 0); M[i * 4 + 3] = -vz[i]; }
}
function dot(a, b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
function spot(x, y, z) { var w = M[3] * x + M[7] * y + M[11] * z + M[15]; return [(M[0] * x + M[4] * y + M[8] * z + M[12]) / w * .5 + .5, .5 - (M[1] * x + M[5] * y + M[9] * z + M[13]) / w * .5, w]; }

// ---------- labels on the food ----------
var TAGS = [[3.5, 8.5, 6, 'Rice: calculated', [5, .02]], [-3.5, -12.5, 5, 'Rasam: calculated', [5, .16]], [18.5, -13.5, 5, 'Curd: from the label', [5, .30]], [17, 8, 5, 'Sugar here: an estimate', [5, .44]], [7.5, -11, 3, 'Sodium: not known', [5, .60]]].map(function (t) { var e = document.createElement('div'); e.className = 'tag'; var s = document.createElement('span'); s.textContent = t[3]; e.appendChild(s); $('#tags').appendChild(e); return { x: t[0], z: t[1], y: t[2], at: t[4], e: e }; });

// ---------- words that appear as if typed ----------
var typed = all('[data-type]').map(function (p) {
  var s = p.textContent, parts = window.Intl && Intl.Segmenter ? Array.from(new Intl.Segmenter('ta', { granularity: 'grapheme' }).segment(s), function (x) { return x.segment; }) : s.split(/(?=[^\u0BBE-\u0BCD\u0BD7])/), sp = document.createElement('span'); p.textContent = '';
  var full = document.createElement('span'); full.className = 'vh'; full.textContent = s; sp.setAttribute('aria-hidden', 'true');
  var cs = parts.map(function (c) { var i = document.createElement('i'); i.textContent = c; sp.appendChild(i); return i; }); p.appendChild(full); p.appendChild(sp);
  return { c: cs, sec: secs.indexOf(p.closest('section')), n: -1 };
});
var says = secs.map(function (s) { return s.querySelector('.say'); }), clockB = $('.clock b'), clockS = $('.clock span'), reply = $('.reply'), words = all('.words li'), yes = $('#yes');
var wave = $('.wave'), bars = []; for (var bi = 0; bi < 13; bi++) { bars.push(document.createElement('b')); wave.appendChild(bars[bi]); }

function measure() {
  W = cv.clientWidth || innerWidth; H = cv.clientHeight || innerHeight; vh = $('.hold').offsetHeight || innerHeight;
  tops = secs.map(function (s) { return s.getBoundingClientRect().top + scrollY; }); hts = secs.map(function (s) { return s.offsetHeight; }); hold = hts.map(function (h) { return clamp(1 - vh / h, .02, 1); }); hold[13] = 1; TOP = says.map(function (e) { return e.offsetTop; });
  plan(); fit(); dirty = true;
}
var scale = 1, dirty = true;
function fit() { var r = Math.min(window.devicePixelRatio || 1, 2) * scale, most = 3.2e6, a = W * H * r * r; if (a > most) r *= Math.sqrt(most / a); var w = Math.round(W * r), h = Math.round(H * r); if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; } }
function where() { var y = scrollY, i = secs.length - 1; while (i > 0 && y < tops[i]) i--; return clamp(i + (y - tops[i]) / hts[i], 0, 14); }

// ---------- drawing ----------
var cur = null;
function use(n) { var q = P[n]; if (cur === q) return q.u; cur = q; gl.useProgram(q.p); var u = q.u; gl.uniformMatrix4fv(u.uM, false, M);
  if (u.uSun) gl.uniform3fv(u.uSun, L.sun); if (u.uAmb) gl.uniform3fv(u.uAmb, L.amb); if (u.uEye) gl.uniform3fv(u.uEye, eye); if (u.uFog) gl.uniform3f(u.uFog, L.amb[0] * .02, L.amb[1] * .015, L.amb[2] * .013); if (u.uGobo) gl.uniform4fv(u.uGobo, L.gobo); if (u.uLamp) gl.uniform4f(u.uLamp, LAMP[0] + 4, 13, LAMP[1] + 1, 2.5); if (u.uLampI) gl.uniform1f(u.uLampI, L.lamp * L.flick); if (u.uShade) gl.uniform4fv(u.uShade, L.shade); if (u.uRes) gl.uniform2f(u.uRes, cv.width, cv.height); if (u.uT) gl.uniform1f(u.uT, time); if (u.uExpo) gl.uniform1f(u.uExpo, L.expo); if (u.uWake) gl.uniform1f(u.uWake, L.wake); if (u.uFocus) gl.uniform1f(u.uFocus, focus); return u; }
function bind(t) { gl.bindTexture(gl.TEXTURE_2D, tex[t]); }
function draw(q, mode) { gl.bindVertexArray(q.v); if (q === grid) gl.drawElements(gl.TRIANGLES, q.n, gl.UNSIGNED_SHORT, 0); else gl.drawArrays(mode === undefined ? gl.TRIANGLE_STRIP : mode, 0, q.n); }
function flat(kind, x, z, w, h, rot, y, air, band) { var u = use('flat'); gl.uniform1f(u.uKind, kind); gl.uniform4f(u.uBox, x, z, w, h); gl.uniform3f(u.uRot, rot, y, 0); gl.uniform1f(u.uAir, air || 0); gl.uniform4fv(u.uBand, band || [0, 0, 0, 0]); draw(quad); }
function glow(kind, x, y, z, w, h, a) { var u = use('glow'); gl.uniform1f(u.uKind, kind); gl.uniform3f(u.uAt, x, y, z); gl.uniform3fv(u.uRight, R); gl.uniform3fv(u.uUp, kind === 1 ? U : [U[0] * .35, .94, U[2] * .35]); gl.uniform4f(u.uS, w, h, 0, 0); gl.uniform1f(u.uAir, a); draw(quad); }
function dish(d) { if (d.a <= .004 || !tex[d.t]) return; var u = use('dish'), air = clamp(d.h / 9, 0, 1); bind(d.t); gl.uniform3f(u.uAt, d.x, d.h, d.z); gl.uniform3fv(u.uRight, R); gl.uniform3fv(u.uUp, U); gl.uniform4f(u.uS, d.s, 1 + (1 - d.q) * .7, d.q, d.spin * clamp((d.h - 13) / 60, 0, 1)); var dep = Math.abs(dot(Fd, [d.x - eye[0], d.h - eye[1], d.z - eye[2]]) - focus) / focus; gl.uniform4f(u.uD, air, d.g, d.a, clamp(dep * 3.4 - 1.0, -.4, 1.7) - .2); draw(quad); }
var LAMP = [35, 31], L = {}, time = 0, wake = 0, pos = 0, shown = -1, PAPER = [21, 43];

function light(p, dt, tall) {
  var s = track(SUN, p); L.sun = s[0]; L.amb = s[1]; L.gobo = s[2]; L.expo = s[3];
  // The power goes: two flickers, then dark. The lamp takes over.
  var cut = at(7, .02); if (p > 6.86 && p < at(7, .14)) { var k = p > cut ? .0 : (Math.sin(p * 460) > .2 && p > 6.93 ? .35 : 1); L.sun = L.sun.map(function (v) { return v * k; }); L.amb = L.amb.map(function (v) { return v * mix(.25, 1, k); }); }
  L.lamp = sm(at(7, .10), at(7, .30), p) * (1 - sm(at(8, 1), 9.0, p) * .72) * (1 - sm(10.92, at(11, .10), p)); L.flick = .92 + .06 * Math.sin(time * 9.1) + .05 * Math.sin(time * 14.3 + 1) + .03 * Math.sin(time * 23.7);
  L.wake = PLATE ? 1 : wake;
  // The side where the words stand lies in shade.
  var i = Math.min(13, Math.floor(p + .32)), c = secs[i].className, y = 1 - 2 * TOP[i] / H, a = [0, y, .84, 0]; // side, height of the words, how dark below, how dark in the middle
  if (!tall) { if (/left/.test(c)) a = [-.94, -.6, 0, 0]; else if (/right/.test(c)) a = [.94, -.6, 0, 0]; else if (/s0/.test(c)) a = [-.55, -.1, .45, 0]; }
  if (/s11/.test(c)) a = [0, y, .1, .55];
  if (PLATE) a = [0, -1, 0, 0]; if (!L.shade) L.shade = a; L.shade = mixA(L.shade, a, dt < 0 ? 1 : 1 - Math.exp(-dt * 5));
}

function frame(dt, p, snap) {
  var tall = W / H < 1 || W <= 820 && W / H < 1.15, i, d, u; if (PLATE) tall = false;
  light(p, snap ? -1 : dt, tall); camera(track(tall ? CAM_T : CAM_W, p)[0], tall); cur = null;
  var next = p > at(11, .9), roll, fold;
  if (!next) { roll = mix(-34, -15, 1 - Math.pow(1 - clamp(wake * 1.05 - .05, 0, 1), 3)); roll = mix(roll, -4, sm(0, at(0, 1), p)); roll = mix(roll, 47, sm(at(0, .8), at(1, .55), p)); fold = Math.PI * .985 * sm(at(10, .04), at(10, .46), p); }
  else { roll = mix(-30, 47, sm(at(11, .95), at(12, .42), p)); fold = 0; }
  gl.viewport(0, 0, cv.width, cv.height); gl.disable(gl.DEPTH_TEST); gl.disable(gl.BLEND); gl.activeTexture(gl.TEXTURE0);
  bind('wood'); flat(0, 0, -40, 330, 260, 0, 0, 0);
  gl.enable(gl.BLEND); gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE);
  // sheets of paper, the older ones underneath
  var pa = sm(at(5, 1) + .1, at(6, .10), p) * (1 - (tall ? sm(at(6, .64), at(6, .92), p) : sm(6.72, 7.02, p))); if (pa > 0 && tex.plan) {
    var px = PAPER[0], pz = PAPER[1] + (1 - pa) * 95, sh = [['old', -5.5, 1.2, .16, .1], ['old2', 5.5, .4, -.13, .14], ['plan', 0, 0, .035, .2]];
    sh.forEach(function (s, k) { flat(3, px + s[1] + .9, pz + s[2] + 1.1, 12.4, 16.6, -s[3], .05, .55); bind(s[0]); var b = k === 2 ? band(p) : null; flat(2, px + s[1], pz + s[2], 10.5, 14.85, -s[3], s[4], 0, b); });
  }
  // the leaf
  gl.uniform1f; u = use('leaf'); bind('leaf'); gl.uniform1f(u.uRoll, roll); gl.uniform1f(u.uFold, fold); gl.uniform4fv(u.uHit, hits[0].concat(hits[1], hits[2], hits[3]));
  if (fold < .05) { gl.uniform1f(u.uPass, 0); draw(grid); }
  if (roll < 46) { var ro = Math.sqrt(1.7 + .55 * (45.6 - roll) / Math.PI), hw = 24.6 * Math.pow(Math.max(1 - Math.pow(1 - Math.min((roll + 44) / 58, 1), 2.15), .02), .62); flat(1, roll + ro * .9 + 1, 1.5, ro * 2.9, hw * 1.35, 0, .1, .85); flat(1, roll - ro * .5, 0, ro * 1.6, hw * 1.2, 0, .6, .45); }
  gl.enable(gl.DEPTH_TEST); gl.clear(gl.DEPTH_BUFFER_BIT); gl.disable(gl.BLEND); u = use('leaf'); bind('leaf'); gl.uniform1f(u.uPass, 1); draw(grid);
  gl.disable(gl.DEPTH_TEST); gl.enable(gl.BLEND);
  // the food
  var list = next ? guests : DISH; list = list.slice().sort(function (a, b) { return (a.x * Fd[0] + a.z * Fd[2] < b.x * Fd[0] + b.z * Fd[2]) ? 1 : -1; });
  gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE);
  for (i = 0; i < list.length; i++) { d = list[i]; if (d.a > .01 && d.h > .2) { var f = 1 / (1 + d.h * .035); flat(1, d.x + d.h * .5, d.z + d.h * .55, d.s * (1.05 + d.h * .012), d.s * (.95 + d.h * .012), 0, .8, .95 * f * d.a); } }
  if (L.lamp > .01 && tex.diya || p > 6.9 && p < 11.9 && tex.diya) flat(1, LAMP[0] + .6, LAMP[1] + 1.4, 6.8, 6, 0, .1, .5);
  gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
  var folded = fold > 2.4, inn = sm(6.9, 7.0, p) * (next ? 0 : 1);
  for (i = 0; i < list.length; i++) if (!(folded && list[i].t !== 'coffee')) dish(list[i]);
  if (inn > 0 && tex.diya) dish({ t: 'diya', x: LAMP[0], z: LAMP[1], s: 7.4, h: 0, a: inn, q: 1, g: 0, spin: 0 });
  // the folding half comes over the food
  if (fold >= .05) { gl.enable(gl.DEPTH_TEST); gl.clear(gl.DEPTH_BUFFER_BIT); gl.disable(gl.BLEND); u = use('leaf'); bind('leaf'); gl.uniform1f(u.uPass, 2); draw(grid); gl.disable(gl.DEPTH_TEST); gl.enable(gl.BLEND); }
  // steam
  for (i = 0; i < list.length; i++) { d = list[i]; if (d.steam && d.st === 2 && d.h < 1) { d.warm = (d.warm || 0) + dt; var k = d.t === 'coffee' ? 1 : .55, fade = k * sm(0, .8, d.warm) * (next || d.t === 'coffee' && p < 4 ? 1 : 1 - sm(d.on[0] + .75, d.on[0] + 1.1, p)); if (fade > .01 && !folded) glow(2, d.x - (d.t === 'coffee' ? .4 : 0), d.t === 'coffee' ? 17.5 : 10, d.z - 1.5, d.t === 'coffee' ? 5.5 : 6.5, d.t === 'coffee' ? 11 : 9, fade * .62); } else d.warm = 0; }
  // the flame, and its smoke when it is out
  if (inn > 0) { var tip = [LAMP[0], LAMP[1]], o = 7.4, fx = .54 * o, fy = -.185 * o, b = [tip[0] + R[0] * fx + U[0] * fy, 1 + U[1] * fy, tip[1] + R[2] * fx + U[2] * fy]; if (L.lamp > .01) { glow(1, b[0], b[1] + 2.5, b[2], 34, 34, L.lamp * L.flick * .75); glow(1, b[0], b[1] + 2.2, b[2], 7, 7, L.lamp * L.flick * .8); glow(0, b[0], b[1] + 3.5, b[2], 2.3, 4.1 * (.94 + .1 * L.flick), Math.min(1, L.lamp * 5)); } var smk = sm(at(11, .10), at(11, .2), p) * (1 - sm(at(11, .6), at(11, .8), p)); if (smk > .01) { var keep = L.amb; L.amb = [.5, .55, .7]; cur = null; glow(2, b[0], b[1] + 11, b[2], 5, 12, smk * .55); L.amb = keep; cur = null; } }
  gl.blendFunc(gl.ONE, gl.ONE); u = use('mote'); gl.uniform1f(u.uPx, cv.height / 900); draw(quadM, gl.POINTS);
}
var quadM = { v: quad.v, n: 70 };
quadM.v = (function () { var d = []; for (var i = 0; i < 140; i++) d.push(0); return vao('m', d).v; })();
function band(p) { for (var i = 0; i < 5; i++) { var a = at(6, .22 + i * .075), b = at(6, .22 + (i + 1) * .075); if (p >= a && p < b) return [(300 + i * 172) / 1414, (450 + i * 172) / 1414, 1, 0]; } if (p >= at(6, .84)) return [(300 + 3 * 172) / 1414, (450 + 3 * 172) / 1414, sm(at(6, .84), at(6, .88), p), 0]; return [0, 0, 0, 0]; }

// ---------- the page's words follow the same clock ----------
var lastClock = '';
function page(p) {
  var y = scrollY, i;
  for (i = 0; i < secs.length; i++) { var a = (y - tops[i]) / vh, end = hts[i] / vh - 1, o = i === 0 ? 1 : sm(-.55, -.16, a); if (i < 13) o *= 1 - sm(end + .06, end + .42, a); o = o.toFixed(3); if (says[i].o !== o) { says[i].o = o; says[i].style.opacity = o; } }
  typed.forEach(function (t) { var a = t.sec === 8 ? [-.16, .16] : t.sec === 3 ? [-.10, .30] : [-.12, .26], n = Math.round(t.c.length * clamp((p - at(t.sec, a[0])) / (at(t.sec, a[1]) - at(t.sec, a[0])), 0, 1)); if (n !== t.n) { t.c.forEach(function (c, k) { c.className = k < n ? 'on' : ''; }); t.n = n; } });
  var talk = p > at(8, .20) && p < 9; reply.classList.toggle('on', p > at(8, .20)); if (talk) bars.forEach(function (b, k) { var v = p < at(8, .85) ? .18 + .8 * Math.abs(Math.sin(time * (3 + k % 4) + k * 1.9) * Math.sin(time * 1.7 + k * .6)) : .12; b.style.transform = 'scaleY(' + v.toFixed(2) + ')'; });
  words.forEach(function (w, k) { w.classList.toggle('on', p > at(10, .30 + k * .035)); });
  var logged = forced || p > at(4, .64); if (yes.on !== logged) { yes.on = logged; yes.firstChild.hidden = logged; yes.lastChild.hidden = !logged; }
  if (p < 3.8 || p > 5.5) forced = false;
  var m = Math.round(track(DAY, p)[0] / 5) * 5, h = Math.floor(m / 60) % 24, t = ((h + 11) % 12 + 1) + ':' + ('0' + m % 60).slice(-2); if (t !== lastClock) { lastClock = t; clockB.textContent = t; clockS.textContent = h >= 4 && h < 12 ? 'காலை' : h >= 12 && h < 16 ? 'மதியம்' : h >= 16 && h < 19 ? 'மாலை' : 'இரவு'; }
  TAGS.forEach(function (t, k) { var on = p > at(t.at[0], t.at[1]) && p < at(5, 1) + .10 && !(W < 400 && TAGS[k + 2] && p > at(5, TAGS[k + 2].at[1])); // on a narrow phone two at a time
    t.e.classList.toggle('on', on); if (p > 4.6 && p < 6.2) { var s = spot(t.x, t.y, t.z), hw = t.w || (t.w = t.e.firstChild.offsetWidth / 2 + 6), x = s[0] * W; t.e.style.transform = 'translate(' + x.toFixed(1) + 'px,' + (s[1] * H).toFixed(1) + 'px)'; var push = Math.max(0, hw + 4 - x) - Math.max(0, x + hw + 4 - W); t.e.firstChild.style.marginLeft = push ? push.toFixed(0) + 'px' : ''; } });
}

var last = 0, slow = 0, calm = 0, ready = false, begun = 0;
function wants(d, p) { if (forced && d.on[0] === 4) return 2; return p >= at(d.on[0], d.on[1]) ? 2 : d.up && p >= at(d.up[0], d.up[1]) ? 1 : 0; }
// Should anything go wrong, the calm page takes over.
function tick(now) { if (dead) return; try { turn(now); } catch (e) { dead = true; giveUp(); console.error(e); } }
function turn(now) {
  requestAnimationFrame(tick); if (document.hidden || !ready) { last = now; return; }
  var raw = (now - last) / 1000; if (raw < .001) return; var to = where(), moving = Math.abs(to - pos) > .0004;
  // Nothing scrolls and nothing falls: half the frames are enough.
  if (!moving && (calm > 40 && raw < .030 || calm > 2400)) { if (calm > 2400) last = now; return; } /* and after a minute or so the picture rests */ last = now; var dt = Math.min(raw, .05); time += dt; if (!begun) begun = now;
  wake = clamp((now - begun) / 2600, 0, 1);
  var snap = Math.abs(to - pos) > 2.2; if (snap) pos = to; else pos += (to - pos) * (1 - Math.exp(-dt * 7.5));
  var busy = moving || wake < 1; hits.forEach(function (h) { h[2] += dt; if (h[2] < 1.2) busy = true; if (h[2] > 3) h[3] = 0; });
  DISH.forEach(function (d) { if (pos < 11.8) step(d, wants(d, pos), dt, snap); else step(d, 0, dt, true); if (d.h > 0 && d.a > 0) busy = true; }); guests.forEach(function (d) { step(d, pos > 11.95 && time > d.t0 ? 2 : 0, dt, false); if (d.h > 0 && d.a > 0) busy = true; });
  if (pos > 12.75) feast(); else if (guests.feast && pos < 12.35) guests = [];
  calm = busy ? 0 : calm + 1; frame(dt, pos, snap || shown < 0); page(pos); shown = pos;
  if (busy && wake >= 1 && raw < .2) { slow = slow * .95 + raw * .05; if (slow > .026 && scale > .55) { scale *= .85; slow = .016; fit(); } }
}

// ---------- your turn ----------
function feast() { if (guests.length) return; guests = DISH.map(function (d, i) { return { t: d.t, x: d.t === 'coffee' ? -38 : d.x, z: d.z, s: d.s, on: [12, 0], n: i, h: 50, v: 0, a: 0, q: 1, qv: 0, st: 0, g: 0, spin: d.spin, steam: d.steam, t0: time + .1 + i * .11 }; }); guests.feast = true; }
var FOOD = [['curdrice', 'curd rice|thayir sadh?am|தயிர்\\s?சாதம்\\S*|தயிர்சாதம்\\S*', 'curd rice', 9.3], ['idli1', 'idl[iy]e?s?|idlies|இட்லி\\S*', 'idli', 6.2], ['dosa', 'dh?osa[is]?s?|dosai|thosai|தோசை\\S*', 'dosa', 9.3], ['vada1', 'v[ao]da[is]?s?|vadai|வடை\\S*', 'vada', 6.2], ['coffee', 'coff?ee|kaapi|kapi|காபி\\S*|காப்பி\\S*', 'coffee', 9.3], ['tea', 'tea|chai|டீ|தேநீர்\\S*', 'tea', 9.3], ['sambar', 'samb[ah]+r|சாம்பார்\\S*', 'sambar', 9.3], ['rasam', 'rasam|ரசம்\\S*|ரசமும்', 'rasam', 9.3], ['curd', 'curd|yogh?urt|thayir|தயிர்\\S*', 'curd', 9.3], ['pongal', 'pongal|பொங்கல்\\S*', 'pongal', 9.3], ['biryani', 'bir[iy]+ani|பிரியாணி\\S*', 'biryani', 9.3], ['rice', 'rice|saadham|sadam|சாதம்\\S*|சாதமும்|சோறு\\S*', 'rice', 9.3], ['poriyal', 'pori[y]?al|beans|பொரியல்\\S*', 'poriyal', 9.3], ['payasam', 'payasam|பாயசம்\\S*|பாயாசம்\\S*', 'payasam', 9.3], ['sundal', 'sundal|சுண்டல்\\S*', 'sundal', 9.3], ['poori', 'poori[s]?|puri[s]?|பூரி\\S*', 'poori', 9.3], ['parotta', 'p[ao]r[ao]tta[s]?|பரோட்டா\\S*|புரோட்டா\\S*', 'parotta', 9.3], ['appam', 'appam[s]?|ஆப்பம்\\S*|ஆப்பமும்', 'appam', 9.3], ['jamun', '(?:gulab )?jamun[s]?|ஜாமூன்\\S*', 'gulab jamun', 9.3], ['fruit_banana', 'bananas?|வாழைப்பழ\\S*', 'banana', 9.3], ['chapati', 'chapp?ath?i[s]?|roti[s]?|சப்பாத்தி\\S*', 'chapati', 9.3], ['uttapam', 'ooth?app?am|uttapp?am|ஊத்தப்பம்\\S*', 'uttapam', 9.3], ['buttermilk', 'buttermilk|m[o]+r|மோர்\\S*', 'buttermilk', 9.3], ['egg_boiled', 'eggs?|muttai|முட்டை\\S*', 'egg', 9.3], ['idiyappam', 'idiyapp?am|இடியாப்பம்\\S*', 'idiyappam', 9.3]];
var PAIR = { egg_boiled: 2, fruit_banana: 2, poori: 2, idiyappam: 2 }, NUM = { a: 1, an: 1, one: 1, two: 2, three: 3, four: 4, oru: 1, onnu: 1, rendu: 2, randu: 2, moonu: 3, naalu: 4, 'ஒரு': 1, 'இரண்டு': 2, 'ரெண்டு': 2, 'மூன்று': 3, 'மூணு': 3, 'நான்கு': 4, 'நாலு': 4 }, PLACES = [[-20, 3], [-2, 9], [-4, -11], [14, -11], [17, 8], [32, -9], [33, 8], [-20, -8], [6, -1], [24, -1]];
function serve(text) {
  var t = ' ' + text.toLowerCase().replace(/buttermilk/g, 'buttermilk').replace(/[.,;!?“”"]/g, ' ') + ' ', found = [];
  FOOD.forEach(function (f) { var m = new RegExp('(?:(\\d+|[^\\s\\d]+)\\s+)?(?:cups? of |cup |plate of |glass of |tumbler )?(?:' + f[1] + ')(?=\\s)', 'g'), r; while ((r = m.exec(t))) { t = t.slice(0, r.index) + r[0].replace(/\S/g, '_') + t.slice(m.lastIndex); var n = r[1] ? NUM[r[1]] || parseInt(r[1], 10) || 1 : 1; found.push({ f: f, n: Math.max(1, n), at: r.index }); } });
  if (!found.length) return null; found.sort(function (a, b) { return a.at - b.at; });
  var put = []; found.forEach(function (x) { var c = Math.min(4, Math.ceil(x.n / (PAIR[x.f[0]] || 1))); for (var i = 0; i < c; i++) put.push(x.f); }); put = put.slice(0, PLACES.length); guests = [];
  put.forEach(function (f, i) { load(f[0]).then(function () { }); guests.push({ t: f[0], x: PLACES[i][0], z: PLACES[i][1], s: f[3], on: [12, 0], n: i, h: 50, v: 0, a: 0, q: 1, qv: 0, st: 0, g: 0, spin: i % 2 ? .5 : -.5, steam: /idli|sambar|coffee|tea|rice|rasam|dosa|vada|pongal|biryani|poori|parotta/.test(f[0]), t0: time + .25 + i * .22 }); });
  return found.map(function (x) { return x.n + ' ' + x.f[2]; }).join(', ');
}
function tell(s) { calm = 0; var r = s.trim() && serve(s); $('#heard').textContent = r ? 'On the leaf: ' + r + '.' : s.trim() ? 'That one is not on this small page. Try idli, dosa, pongal or biryani.' : 'Name something you like, for example 2 vada and a coffee.'; dirty = true; }
$('#try').addEventListener('submit', function (e) { e.preventDefault(); tell($('#ate').value); if (matchMedia('(pointer: coarse)').matches) $('#ate').blur(); });
all('.chips button').forEach(function (b) { b.addEventListener('click', function () { $('#ate').value = b.textContent; tell(b.textContent); }); });
yes.addEventListener('click', function () { forced = true; calm = 0; });
// Whoever moves by keyboard always lands on words that are visible.
document.addEventListener('focusin', function (e) { var s = e.target.closest && e.target.closest('main > section'); if (!s) return; var i = secs.indexOf(s), y = scrollY; if (y < tops[i] - vh * .15 || y > tops[i] + hts[i] - vh * .95) scrollTo(0, Math.min(tops[i] + (hts[i] - vh) * .5, tops[i] + vh)); });

// ---------- start ----------
var first = [load('wood', { rgb: true, rep: true, flat: true }), load('leaf', { flat: true }, small ? 'leaf-s' : 'leaf')];
measure(); addEventListener('resize', function () { calm = 0; measure(); }); if (document.fonts) document.fonts.ready.then(measure); if (window.ResizeObserver) new ResizeObserver(function () { measure(); }).observe($('main'));
Promise.all(first).then(function () {
  ready = true; pos = where(); if (pos > .6) begun = performance.now() - 5000; root.classList.add('lit');
  requestAnimationFrame(tick);
  return Promise.all(DISH.map(function (d) { return load(d.t); }).concat(load('diya'), document.fonts ? Promise.all(['700 84px Arima', '500 52px Catamaran', '700 46px Catamaran'].map(function (f) { return document.fonts.load(f); })) : 0));
}).then(function () { upload('plan', sheet('From July'), { flat: true }); upload('old', sheet('From January', 1), { flat: true }); upload('old2', sheet('From April', 1), { flat: true }); }).catch(function (e) { if (!ready) giveUp(); console.error(e); });
})();
