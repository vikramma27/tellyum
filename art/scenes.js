// The banana leaf, the table and the icon, in the same light as the dishes.
const LEAFLIB = `
const float LX=34.0;
float hw(float x){float t=sat((x+LX)/(2.*LX));float a=1.-min(t/.66,1.);return 24.6*pow(max(1.-pow(a,2.15),0.),.62)*(1.-.05*smoothstep(.7,1.,t));}
float vs(vec2 q){float z=abs(q.y);return q.x+.20*z+.0065*z*z;} // side veins sweep towards the tip
float lh(vec2 q){float z=abs(q.y),w=max(hw(q.x),.5),e=sat(z/w);float s=vs(q),sd=q.y>0.?1.:-1.;
  float h=.62+.55*(1.-exp(-z*.22))-.34*exp(-z*z*1.6);
  h+=smoothstep(.25,1.,e)*(.42*sin(s*.33+sd*1.3)+.22*sin(s*.71+sd*2.))+.12*sin(q.x*.21+z*.16+sd)*smoothstep(.02,.3,e);
  h+=.75*pow(e,6.)*sin(s*.24+sd*2.2);return h;}
float tearS(vec2 q){float s=vs(q),d=9.;vec4 tp[4]=vec4[4](vec4(-9.,1.,4.6,.32),vec4(13.5,1.,7.,.42),vec4(3.,-1.,6.,.38),vec4(22.,-1.,3.6,.28));
  for(int i=0;i<4;i++){vec4 t=tp[i];if(q.y*t.y<0.)continue;float w=hw(q.x),e=(abs(q.y)-(w-t.z))/t.z;d=min(d,abs(s-t.x-7.-.0065*600.+.15*sin(abs(q.y)*2.))-t.w*sat(e)*step(0.,e));}return d;}
float leafD(vec3 p){vec2 q=p.xz;float h=lh(q);float w=hw(q.x)+.12*sin(vs(q)*1.9)+.10*ns2(q*1.1);
  float d=abs(p.y-h)-.045;float e=max(abs(q.y)-w,max((q.x-34.4*(1.-.0050*q.y)+.25*sin(q.y*.5)+.12*ns2(q)),-q.x-LX));return max(d,max(e*.7,-tearS(q)));}
`;
const LEAFMAT = `vec2 q=p.xz;float z=abs(q.y),s=vs(q),w=max(hw(q.x),.5),e=sat(z/w);
  float w1=fbm(vec3(q*.10,1.)),w2=fbm(vec3(s*.55,z*.045,q.y>0.?3.:9.)),v=.5+.5*sin(s*21.),mj=pow(.5+.5*sin(s*5.6+.6*ns(vec3(s*.5,1.,2.))),14.);
  vec3 c=mix(vec3(.050,.155,.016),vec3(.115,.265,.026),sat(.20+.75*w2+.35*(w1-.5)));
  c*=.93+.10*v;c=mix(c,vec3(.17,.33,.05),mj*.22);
  c=mix(c,vec3(.17,.30,.035),.55*pow(e,5.));c=mix(c,vec3(.26,.19,.045),smoothstep(.988,1.004,e+.01*ns(vec3(s*2.,1.,1.)))*.7);
  float rib=.62*(.45+.55*smoothstep(-LX,LX,q.x));float rm=smoothstep(rib,rib*.62,z);c=mix(c,vec3(.36,.46,.13)*(.88+.2*ns(vec3(q.x*.5,q.y*14.,1.))),rm);
  M.c=c;M.ro=.33+.10*w1;M.f0=.045;M.tl=mix(.18,.42,e*e);M.ss=0.;`;
const LEAFBUMP = `vec2 q=p.xz;float z=abs(q.y),s=vs(q);float rib=.62*(.45+.55*smoothstep(-LX,LX,q.x));float a=smoothstep(rib*.8,rib*1.6,z);
  return a*(.0050*sin(s*21.)+.016*pow(.5+.5*sin(s*5.6+.6*ns(vec3(s*.5,1.,2.))),10.)+.03*ns(vec3(s*1.2,z*.12,2.)))+(1.-a)*.02*sin(q.y*16.);`;
const DROPS = [[-17, -6, .62], [-15.6, -5.2, .3], [-18.3, -7.6, .22], [9, 16, .7], [10.6, 15.2, .34], [21.5, -14, .55], [22.6, -15.4, .26], [-6, 15.4, .4], [27, 10.5, .45], [-23.5, 5.2, .36], [2.4, -17.6, .42]];
DISHES.leaf = {
  w: 1440, h: 1000, half: 34.95, target: [0, .6, .9], bound: [39.5, 3.2, 27], tile: 360, spp: 420, step: .8, bounces: 5, floor: 'vec3(.035,.016,.008)',
  lib: LEAFLIB, scene: `U(leafD(p),F(0));float l=liquid(p);if(gWat)U(l,WATER);`,
  liquid: `float d=9.;vec3 q;` + DROPS.map(([x, z, r0]) => [x, z, r0 * 1.45]).map(([x, z, r]) => `q=vec3(${f(x)},0.,${f(z)});if(abs(p.x-q.x)+abs(p.z-q.z)<3.)d=min(d,ell(p-vec3(q.x,lh(q.xz)+${f(r * .16)},q.z),vec3(${f(r)},${f(r * .66)},${f(r * .92)})));`).join('') + 'return d;',
  mat: LEAFMAT, bump: LEAFBUMP,
};
DISHES.table = {
  w: 1080, h: 1600, half: 26.2, target: [0, 1, 0], bound: [60, 1.0, 95], tile: 360, spp: 500, bounces: 3, expo: .40, floor: 'vec3(.02)',
  lib: `float pl(vec2 q){return q.x+.03*sin(q.y*.05);}
  vec3 wood(vec2 q){float id=floor(pl(q)/17.5+.5);q+=vec2(id*31.7,id*83.1);vec2 u=vec2(q.x,q.y*.045);
    float wv=fbm(vec3(u*.22,id))*7.+.6*fbm(vec3(u*vec2(.9,1.6),2.));float ring=fbm(vec3(q.x*.9+wv*3.,q.y*.018,id+3.));
    float fib=ns(vec3(q.x*13.,q.y*.35,1.))*.6+ns(vec3(q.x*31.,q.y*.8,7.))*.4;float pore=smoothstep(.74,.86,ns(vec3(q.x*19.,q.y*1.1,5.)));return vec3(ring,fib,pore);}`,
  scene: `float g=abs(fract(pl(p.xz)/17.5)-.5)*17.5;g=8.75-g;float k=abs(fract(pl(p.xz)/17.5+.5)-.5)*17.5;U(p.y-1.+.0*g+.10*smoothstep(8.62,8.74,k),F(0));`,
  mat: `vec3 w=wood(p.xz);float k=abs(fract(pl(p.xz)/17.5+.5)-.5)*17.5;vec3 c=mix(vec3(.034,.0145,.0080),vec3(.066,.027,.0125),smoothstep(.15,.85,w.x));c*=.78+.40*w.y;c*=1.-.45*w.z;c*=1.-.8*smoothstep(8.6,8.72,k);
    c*=.92+.16*h13(ivec3(floor(pl(p.xz)/17.5+.5),3,4));M.c=c;M.ro=.42+.12*w.y;M.f0=.032;`,
  bump: `vec3 w=wood(p.xz);return .004*w.y-.010*w.z;`,
};
// ---------- app icon: a puffed golden round on a leaf whose veins fan out like rays ----------
const ICON = (leaf, sun) => ({
  w: leaf && sun ? 1024 : 432, h: leaf && sun ? 1024 : 432, half: 10, el: 74, target: [0, .8, .1], bound: [13, 4.6, 13], tile: 256, spp: 320, step: .62, expo: .56, floor: 'vec3(.04,.11,.02)',
  lib: `float H(vec2 q){float r=length(q-vec2(0,-.15))/(4.75+.06*sin(atan(q.y,q.x)*3.+1.));return .25+(r<1.?2.5*pow(1.-pow(r,2.5),.60):-(r-1.)*6.)+(r<1.?.07*sin(q.x*1.9+q.y)*sin(q.y*1.7):0.);}
  ` + pile('gr', { H: 'H', min: .2, cell: .50, layers: 3, shape: 'ell(q,vec3(.47+.08*s.z,.150,.160))', mat: 'F(1)', dy: .15, tilt: 1.0, jy: .16, sink: .2 }) + `
  float fan(vec2 q){return atan(q.x,abs(q.y)+3.2)*9.;}`,
  scene: (sun ? 'gr(p);' : '') + (leaf ? `{vec2 q=p.xz;float z=abs(q.y+.15);float h=.52+.35*(1.-exp(-z*.5))-.22*exp(-z*z*3.)+.10*sin(q.x*.4+q.y*.3);U((p.y-h)*.75,F(0));}` : ''),
  mat: `if(m<.5){vec2 q=p.xz;q.y+=.15;float z=abs(q.y),s=fan(q);float w=fbm(vec3(s*.9,z*.05,q.y>0.?3.:9.));float mj=pow(.5+.5*sin(s*6.2831853*.5),6.);float R=length(q);
     vec3 c=mix(vec3(.018,.085,.012),vec3(.050,.170,.022),w);c=mix(c,vec3(.12,.30,.04),mj*.55);c*=mix(1.25,.42,smoothstep(3.,12.5,R));float rm=smoothstep(.42,.26,z);c=mix(c,vec3(.34,.44,.12)*mix(1.,.55,smoothstep(3.,12.,R)),rm);M.c=c;M.ro=.40;M.f0=.04;}
    else{float r=length(p.xz);M.c=mix(vec3(.92,.56,.040),vec3(.86,.40,.018),a);M.c=mix(M.c,vec3(.80,.26,.010),smoothstep(3.2,4.9,r)*.8);M.ro=.22;M.f0=.045;M.ss=.22;}`,
  bump: `if(m<.5){vec2 q=p.xz;q.y+=.15;float z=abs(q.y),s=fan(q);return smoothstep(.4,.9,z)*(.05*pow(.5+.5*sin(s*6.2831853*.5),4.));}return .02*fbm(p*3.);`,
});
DISHES.icon = ICON(true, true); DISHES.icon_foreground = ICON(false, true); DISHES.icon_background = ICON(true, false);
// ---------- app icon since 1.1: breakfast that smiles. One idli on its own (the two eyes are the same one), the folded dosa is the mouth; icon.py puts them on the leaf ----------
DISHES.icon_idli = { ...DISHES.idli, w: 640, h: 640, half: 4.6, el: 80, target: [0, 1.2, 0], bound: [4.4, 3, 4.4], scene: `U(idl(p-vec3(0,1.22,0)),F(0),0.);` };
DISHES.icon_dosa = { ...DISHES.dosa, w: 1024, h: 1024 };
