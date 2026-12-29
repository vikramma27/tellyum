// Every food is a small procedural sculpture: `scene` (distances), `mat` (colour/surface), `bump` (micro relief).
const DISHES = {};
const f = x => { const s = (+x).toFixed(4); return s; };
const v3 = a => `vec3(${a.map(f).join(',')})`;
function rng(s) { return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }
// place a shape: expression uses q. ry,rz,rx in radians
let oc = 0;
function obj(expr, pos, r, mat, aux = 0) {
  const [ry, rz, rx] = r || [0, 0, 0], n = 'q' + (oc++);
  return `{vec3 q=p-${v3(pos)};float b_=length(q);if(b_<gD+4.){${ry ? `q.xz=rot(${f(ry)})*q.xz;` : ''}${rz ? `q.xy=rot(${f(rz)})*q.xy;` : ''}${rx ? `q.yz=rot(${f(rx)})*q.yz;` : ''}U(${expr},${mat},${f(aux)});}}\n`;
}
// thousands of grains: three jittered layers riding on a height function
function pile(name, o) {
  const L = o.layers || 3;
  return `void ${name}(vec3 p){float h=${o.H}(p.xz);float dv=(p.y-h-${f(o.top || .35)});if(dv>.35){U(dv*${f(o.slope || .55)},${o.mat});return;}
  float best=9.,id=0.;
  for(int l=0;l<${L};l++){vec2 off=vec2(float(l)*.37,float(l)*.61);vec2 g=p.xz/${f(o.cell)}+off;ivec2 c0=ivec2(floor(g));
   for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){ivec2 c=c0+ivec2(i,j);vec4 r=h4(ivec3(c,l*31+${o.seed || 3}));vec4 s=h4(ivec3(c,l*31+${(o.seed || 3) + 500}));
    if(s.w>${f(o.prob || 1)})continue;vec2 k=(vec2(c)+.5+(r.xy-.5)*${f(o.jit ?? .8)}-off)*${f(o.cell)};float hc=${o.H}(k);if(hc<${f(o.min ?? 0)})continue;
    float e=.15;vec2 gr=vec2(${o.H}(k+vec2(e,0))-hc,${o.H}(k+vec2(0,e))-hc)/e;
    vec3 q=p-vec3(k.x,hc+${f(o.lift ?? .02)}+(float(l)-${f((L - 1) / 2)})*${f(o.dy ?? .13)}+(s.x-.5)*${f(o.jy ?? .12)},k.y);q.y-=0.;
    vec3 up=normalize(vec3(-gr.x,1.,-gr.y));vec3 tx=normalize(cross(vec3(0,0,1),up));vec3 tz=cross(up,tx);q=vec3(dot(q,tx),dot(q,up),dot(q,tz));
    q.xz=rot(r.z*6.283)*q.xz;q.xy=rot((s.y-.5)*${f(o.tilt ?? .9)})*q.xy;
    float d=${o.shape};if(d<best){best=d;id=r.w;}}}
  U(min(best,${f(o.cell * .55)}),${o.mat},id);
  ${o.fill === false ? '' : `U((p.y-h+${f(o.sink ?? .10)})*${f(o.slope || .55)},${o.fillMat || o.mat},.5);`}}
`;
}
// flat garnish scattered on a height function: seeds, leaf flecks
function sprinkle(name, o) {
  return `void ${name}(vec3 p){float h=${o.H}(p.xz);float dv=p.y-h-${f(o.top || .15)};if(dv>.3){U(dv*.6,${o.mat});return;}
  vec2 g=p.xz/${f(o.cell)};ivec2 c0=ivec2(floor(g));float best=9.,id=0.;
  for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){ivec2 c=c0+ivec2(i,j);vec4 r=h4(ivec3(c,${o.seed || 71}));vec4 s=h4(ivec3(c,${(o.seed || 71) + 900}));if(s.w>${f(o.prob)})continue;
   vec2 k=(vec2(c)+.5+(r.xy-.5)*.8)*${f(o.cell)};if(length(k*${o.ks || 'vec2(1)'})>${f(o.R)})continue;vec3 q=p-vec3(k.x,${o.H}(k)+${f(o.lift ?? .03)},k.y);
   q.xz=rot(r.z*6.283)*q.xz;q.xy=rot((s.y-.5)*${f(o.tilt ?? .7)})*q.xy;q.yz=rot((s.z-.5)*${f(o.tilt ?? .7)})*q.yz;float d=${o.shape};if(d<best){best=d;id=r.w;}}
  U(min(best,${f(o.cell * .5)}),${o.mat},id);}
`;
}
const SEEDSH = 'length(q)-.075-.02*s.x';
const CORISH = '(length(vec2(max(length(q.xz*vec2(1.,1.3))-.17-.05*sin(atan(q.z,q.x)*3.+s.x*6.)-.05*s.x,0.),max(abs(q.y-.25*q.x*q.x)-.008,0.)))-.014)*.8';
const leaves = (list) => list.map(([x, y, z, ry, L, rz, rx], i) => obj(`leafS(q,${f(L || 1.1)},${f((L || 1.1) * .36)})`, [x, y, z], [ry, rz || 0, rx || 0], 'CLEAF', (i * .37) % 1)).join('');

// ---------- small steel katori with something in it ----------
const LY = 2.55, LR = 4.22;
function bowl(o) {
  if (o.k === undefined) o.k = 1.1;
  const lib = `float S(vec2 q){float r=length(q);return ${f(o.y || LY)}+${o.surf || '0.'}+.05*smoothstep(3.7,4.2,r);}\n` + (o.lib || '')
    + (o.seeds ? sprinkle('seeds', { H: 'S', cell: .62, prob: o.seeds, R: 3.7, shape: SEEDSH, mat: 'SEED', seed: 11 }) : '')
    + (o.cori ? sprinkle('cori', { H: 'S', cell: .8, prob: o.cori, R: 3.6, shape: CORISH, mat: 'CORI', seed: 47, lift: .06 }) : '');
  return {
    lib, target: [0, 1.9 * (o.k || 1), 0], bound: [4.75 * (o.k || 1), (o.top || 4.3) * (o.k || 1), 4.75 * (o.k || 1)], step: o.step || .8, half: 9.3,
    scene: `${o.k ? `p/=${f(o.k)};` : ''}U(lathe_katori(p),STEEL);float s0=S(p.xz);
    if(gWat||${o.water ? 'false' : 'true'})if(p.y>s0-.6){float d=(p.y-s0)*.8;${o.near || ''}U(max(max(d,s0-.45-p.y),length(p.xz)-${f(LR)}),${o.fillM || 'F(0)'});}else U(s0-p.y+.02,${o.fillM || 'F(0)'});
    ${o.seeds ? 'seeds(p);' : ''}${o.cori ? 'cori(p);' : ''}${o.items || ''}${o.k ? `gD*=${f(o.k)};` : ''}`,
    mat: `if(m<.5){${o.mat}}${o.mat2 || ''}`, coat: o.coat === null ? '' : `if(m>=8.&&m<=19.&&m!=OIL&&m!=WATER){float k=smoothstep(.30,-.02,p.y-S(p.xz))+.55*smoothstep(.45,.75,fbm(p*1.9+a));Mat G=M;{Mat M;M.c=vec3(.5);M.ro=.3;M.f0=.04;M.me=0.;M.ss=0.;M.tl=0.;M.gl=0.;${o.mat}G.c=M.c;}M.c=mix(M.c,G.c,sat(k)*.8);M.ro=min(M.ro,.16);}`,
    bump: `if(m<.5){${o.bump || 'return .02*fbm(p*3.);'}}${o.bump2 || ''}`, expo: o.expo, spp: o.spp,
  };
}
// floating oil: round lenses that merge, darker and glassier than the gravy
const oilF = (sc, th) => `vec3 ov=vor(vec3(p.x*${f(sc)}+ns2(p.xz*1.5)*.9,3.,p.z*${f(sc)}+ns2(p.xz*1.5+9.)*.9));float oil=smoothstep(${f(th)},${f(th - .07)},ov.x);`;

DISHES.idli = {
  target: [0, .9, 0], bound: [8.6, 4.2, 6], step: .8, spp: 400,
  lib: `float idl(vec3 q){float r=length(q.xz);float t=q.y>0.?1.42:1.25;float e=pow(pow(r/3.78,2.25)+pow(abs(q.y)/t,1.75),1./2.);float d=(e-1.)*min(t,3.78)*.72;
   d+=.07*(fbm(q*.6+3.)-.5)+.014*(ns(q*5.)-.5);
   if(d<.12){vec3 v=vor(q*3.1);d+=.085*smoothstep(.34,.12,v.x)*step(.60,v.z);v=vor(q*6.2+4.);d+=.040*smoothstep(.38,.14,v.x)*step(.3,v.z);}return d;}`,
  scene: `{vec3 q=p-vec3(-3.05,1.22,-.9);U(idl(q),F(0),0.);}
   {vec3 q=p-vec3(3.0,1.95,.9);q.xy=rot(-.26)*q.xy;q.yz=rot(.10)*q.yz;q.xz=rot(1.9)*q.xz;U(idl(q+vec3(0,0,0)),F(0),1.);}`,
  mat: `float w=fbm(p*1.4);M.c=mix(vec3(.90,.850,.735),vec3(.85,.775,.63),w);M.ro=.52;M.f0=.035;M.ss=.22;`,
  bump: `return .020*fbm(p*9.);`,
};

DISHES.dosa = {
  target: [0, .4, .2], bound: [9.25, 3.6, 8.2], step: .62, half: 9.3,
  lib: `const float ZF=-4.2;
  vec3 W(vec3 p){p.xz=rot(-.20)*p.xz;return p;}
  float hh(vec2 q){float z=q.y-ZF;return .50+.62*exp(-z*.42)+.17*sin(q.x*.55+1.)*smoothstep(0.,5.,z)+.10*sin(q.x*.9-q.y*.8)+.05*ns2(q*1.6);}
  float R0(vec2 q){float a=atan(q.x,q.y-ZF);return 8.55+.22*sin(a*5.+1.)+.18*ns2(vec2(a*9.,2.))+.10*ns2(vec2(a*31.,5.));}
  vec2 pc(vec2 q){return q-vec2(0.,ZF);}`,
  scene: `p=W(p);vec2 q=p.xz;float z=q.y-ZF+.10*sin(q.x*.7)+.05*sin(q.x*2.3);float r=length(pc(q));float R=R0(q);float up=.45*smoothstep(R-1.6,R,r);
   float h=hh(q)+up;float e=1.15; // the fold: the sheet rolls over in a quarter ellipse
   float dr=z<e?h*(1.-sqrt(max(0.,1.-pow((e-z)/e,2.)))):0.;h-=dr*.92;
   float top=max(max((abs(p.y-h)-.075),(r-R)),-z-.02);
   U(top*(z<e?.6:.85),F(0));
   float R2=R+.38-.5*ns2(vec2(atan(q.x,z)*6.,8.));float h2=.12+.22*smoothstep(R2-1.2,R2,r)+.04*ns2(q*2.);
   U(max(max(abs(p.y-h2)-.07,r-R2),-z+.25)*.85,F(1));`,
  mat: `p=W(p);vec2 q=pc(p.xz);float r=length(q),an=atan(q.x,q.y);float w=fbm(vec3(p.xz*.7,2.));
   float sp=.5+.5*sin(r*5.6+an+2.2*(w-.5));float lace=vor(vec3(p.xz*3.1,1.)).x;float fine=vor(vec3(p.xz*8.,4.)).x;
   float br=.34+.62*(w-.5)+.20*sp*smoothstep(.8,2.5,r)+.34*smoothstep(6.0,8.7,r)+.18*smoothstep(.55,.15,lace)-.10*smoothstep(.2,.5,fine)+.16*smoothstep(1.4,.2,q.y);
   br+=.30*(fbm(vec3(p.xz*2.6,9.))-.5);
   vec3 c=mix(vec3(.84,.54,.20),vec3(.70,.32,.07),smoothstep(.2,.55,br));c=mix(c,vec3(.40,.125,.022),smoothstep(.52,.90,br));c=mix(c,vec3(.15,.045,.013),smoothstep(.92,1.25,br));
   M.c=c;M.ro=mix(.42,.28,sat(br));M.f0=.045;M.ss=.06;if(m>.5)M.c*=vec3(.80,.68,.55);`,
  bump: `p=W(p);vec2 q=pc(p.xz);float r=length(q),an=atan(q.x,q.y);float w=fbm(vec3(p.xz*.7,2.));float sp=.5+.5*sin(r*5.6+an+2.2*(w-.5));vec3 v=vor(vec3(p.xz*4.2,1.));
   return .045*sp*smoothstep(.8,2.5,r)-.055*smoothstep(.36,.08,v.x)-.025*smoothstep(.4,.1,vor(vec3(p.xz*9.,3.)).x)+.02*fbm(p*7.);`,
};

DISHES.sambar = bowl({
  surf: '.05*fbm(vec3(q*1.1,1.))',
  near: `float cd=min(min(length(p.xz-vec2(-1.7,.9))-.9,length(p.xz-vec2(1.9,-.8))-.8),length(p.xz-vec2(.4,1.9))-.7);d-=.10*smoothstep(.6,-.1,cd);`,
  mat: oilF(1.5, .30) + `float w=fbm(p*2.2);float gr=smoothstep(.55,.80,fbm(p*3.4+5.));M.c=mix(vec3(.46,.135,.014),vec3(.58,.205,.025),w);M.c=mix(M.c,vec3(.70,.34,.06),gr*.55);
    M.c=mix(M.c,vec3(.40,.055,.005),oil*.8);M.ro=mix(.22,.04,oil);M.f0=.04;M.ss=.10;`,
  bump: oilF(1.5, .30) + `return mix(.055*fbm(p*3.),.012,oil);`,
  seeds: .32, cori: .30,
  items: obj('cyl(q.yxz,.62,1.35,.12)-.02*ns(q*4.)', [-1.75, 2.62, .8], [.55, .06, 0], 'DRUM')
    + obj('cyl(q,.72,.32,.10)', [1.9, 2.72, -.9], [0, .22, .15], 'CARROT')
    + obj('cyl(q,.55,.30,.10)', [.35, 2.66, 1.95], [0, -.2, -.25], 'CARROT')
    + obj('ell(q,vec3(.62,.52,.55))', [-.3, 2.55, -2.1], [.3, 0, 0], 'ONION') + obj('ell(q,vec3(.55,.48,.5))', [2.35, 2.52, 1.2], [1, 0, 0], 'ONION')
    + obj('box(q,vec3(.75,.16,.6),.14)', [-2.3, 2.66, -1.2], [.8, .25, .1], 'TOMATO')
    + leaves([[.45, 2.80, -.35, .5, 1.15, .06], [1.15, 2.78, .75, -.7, 1.0, -.05], [-.7, 2.78, 2.6, 2.6, .95]]),
});

DISHES.rice = {
  target: [0, 1.0, 0], bound: [8.6, 4.6, 8.2], step: .75, spp: 420,
  lib: `float H(vec2 q){float r=length(q*vec2(1.,1.08));float a=atan(q.y,q.x);r+=.45*sin(a*3.+1.)+.28*sin(a*5.+3.)+.2*sin(q.x*2.1)*sin(q.y*1.8);float t=r/7.3;return 4.3*(1.-smoothstep(-.35,1.08,t))-.22+.10*sin(q.x*1.7+q.y)*sin(q.y*2.1);}
  ` + pile('grains', { H: 'H', cell: .36, layers: 3, shape: 'ell(q,vec3(.36+.06*s.z,.098,.104))', mat: 'F(0)', dy: .12, tilt: 1.3, jy: .16, sink: .2 }),
  scene: `grains(p);`,
  mat: `M.c=mix(vec3(.93,.905,.84),vec3(.88,.84,.74),a);M.ro=.30;M.f0=.04;M.ss=.14;`, bump: `return .006*fbm(p*8.);`,
};

const tumbler = (mat, H, r0, r1, th = .05) => `{vec2 q=vec2(length(p.xz-TX.xz),p.y-TX.y);float d=min(seg(q,vec2(0,.12),vec2(${f(r0 - .12)},.12)),min(seg(q,vec2(${f(r0 - .12)},.12),vec2(${f(r0)},.3)),bez(q,vec2(${f(r0)},.3),vec2(${f(r0 + .1)},${f(H * .5)}),vec2(${f(r1)},${f(H)}))))-${f(th)};
   d=min(d,length(q-vec2(${f(r1 + .07)},${f(H)}))-.11);U(d,${mat});}`;
function hotDrink(metal, liquidMat, bub) {
  return {
    target: [0, 3.0, 0], bound: [6.1, 8.4, 6.1], step: .85, lib: `const vec3 TX=vec3(-.35,.25,-.25);`,
    scene: `{vec2 q=vec2(length(p.xz),p.y);float d=min(seg(q,vec2(0,.1),vec2(3.3,.1)),bez(q,vec2(3.3,.1),vec2(4.7,.12),vec2(4.85,2.3)))-.06;d=min(d,bez(q,vec2(4.85,2.3),vec2(4.9,2.62),vec2(5.55,2.66))-.07);d=min(d,length(q-vec2(5.6,2.66))-.12);U(d,${metal});}
    ${tumbler(metal, 7.2, 2.35, 3.0)}
    {vec3 q=p-TX;float r=length(q.xz);float s=6.45+.10*smoothstep(2.4,2.9,r)+${bub ? `.09*fbm(q*1.5)` : '0.'};U(max(max(q.y-s,s-.4-q.y),r-2.86)*.85,F(0));}`,
    mat: liquidMat, bump: bub ? `vec3 v=vor(p*vec3(5.2,2.,5.2));vec3 w=vor(p*vec3(11.,3.,11.)+5.);return .05*sqrt(max(0.,.36-v.x*v.x))+.03*sqrt(max(0.,.3-w.x*w.x));` : `return .003*ns(p*1.5);`,
  };
}
DISHES.coffee = hotDrink('BRASS', `vec3 q=p-TX;float r=length(q.xz);vec3 v=vor(p*vec3(5.2,2.,5.2));float w=fbm(p*1.3);float sw=.5+.5*sin(r*3.4+atan(q.z,q.x)*2.+w*5.);
  M.c=mix(vec3(.74,.50,.28),vec3(.52,.27,.11),sat(sw*.55+w*.5-.1));M.c=mix(M.c,vec3(.36,.15,.05),smoothstep(2.3,2.85,r)*.7);M.c*=.86+.3*smoothstep(.1,.6,v.x);M.ro=.22;M.f0=.04;M.ss=.12;`, true);

// ================= katori dishes =================
const cubes = (list, mat) => list.map(([x, y, z, a, b, s], i) => obj(`box(q,vec3(${f(s)},${f(s * .85)},${f(s * .95)}),${f(s * .3)})-.05*ns(q*3.)`, [x, y, z], [a, b, .2], mat, i * .3 % 1)).join('');
DISHES.rasam = bowl({
  surf: '.012*sin(q.x*1.3+q.y)', coat: null, seeds: .16, cori: .55,
  mat: `float r=length(p.xz);float w=fbm(p*1.1);vec3 ov=vor(vec3(p.x*2.3+ns2(p.xz)*.6,3.,p.z*2.3));float o=smoothstep(.24,.18,ov.x)*step(.45,ov.z);
   M.c=mix(vec3(.30,.060,.006),vec3(.42,.115,.012),smoothstep(.3,.7,w));M.c*=mix(1.,.55,smoothstep(3.0,1.0,r));M.c=mix(M.c,vec3(.55,.20,.02),o*.6);M.ro=.045;M.f0=.045;M.ss=.35;`,
  bump: `return .010*fbm(p*1.6);`,
  items: obj('box(q,vec3(.85,.07,.55),.07)', [-1.3, 2.55, .9], [.5, .06, .1], 'TOMATO') + obj('box(q,vec3(.6,.07,.5),.07)', [1.5, 2.55, 1.4], [-.8, -.05, .08], 'TOMATO')
    + obj('cap(q,1.1,.17)', [1.2, 2.56, -1.5], [.5, 0, 0], 'CHILI') + leaves([[-.4, 2.62, -1.0, 2.4, 1.2, .05], [.5, 2.62, .2, .3, 1.05]]),
});
DISHES.curry_red = bowl({
  surf: '.10*fbm(vec3(q*.9,1.))', near: `float cd=min(length(p.xz-vec2(-1.3,-.3))-1.3,length(p.xz-vec2(1.7,.9))-1.1);d-=.16*smoothstep(.7,-.1,cd);`,
  mat: oilF(1.15, .42) + `float w=fbm(p*2.);M.c=mix(vec3(.40,.030,.006),vec3(.56,.085,.012),w);M.c=mix(M.c,vec3(.34,.018,.002),oil*.8);M.ro=mix(.20,.035,oil);M.f0=.045;M.ss=.08;`,
  bump: oilF(1.15, .42) + `return mix(.075*fbm(p*3.2),.01,oil);`, cori: .30,
  items: cubes([[-1.5, 2.75, -.5, .4, .15, .85], [1.6, 2.7, .9, 1.1, -.2, .8], [.6, 2.62, -2.0, .2, .1, .62]], 'MEAT') + leaves([[-.2, 2.95, .9, .7, 1.15, .1], [.5, 2.92, .1, -.6, 1.0]]),
});
DISHES.curry_brown = bowl({
  surf: '.10*fbm(vec3(q*1.0,4.))', near: `float cd=min(length(p.xz-vec2(-1.2,.8))-1.2,length(p.xz-vec2(1.6,-.6))-1.2);d-=.14*smoothstep(.7,-.1,cd);`,
  mat: oilF(1.0, .30) + `float w=fbm(p*2.4);M.c=mix(vec3(.105,.036,.010),vec3(.20,.080,.022),w);M.c=mix(M.c,vec3(.13,.030,.004),oil*.8);M.ro=mix(.22,.035,oil);M.f0=.045;M.ss=.04;`,
  bump: oilF(1.0, .30) + `return mix(.085*fbm(p*3.6),.01,oil);`, seeds: .10,
  items: obj('ell(q,vec3(1.15,.8,.72))-.03*ns(q*3.)', [-1.3, 2.62, .8], [.4, 0, 0], 'F(1)') + obj('ell(q,vec3(1.1,.75,.72))-.03*ns(q*3.)', [1.7, 2.62, -.7], [-.5, 0, 0], 'F(1)')
    + obj('ell(q,vec3(.45,.4,.42))', [.6, 2.64, 1.9], [0, 0, 0], 'ONION') + obj('ell(q,vec3(.42,.38,.42))', [-1.2, 2.64, -1.8], [0, 0, 0], 'ONION') + leaves([[.4, 2.86, .5, -.9, 1.15, .08], [.0, 2.82, -.9, .5, 1.05]]),
  mat2: `else{M.c=mix(vec3(.075,.018,.030),vec3(.16,.05,.03),fbm(p*2.));M.ro=.14;M.f0=.05;}`,
});
DISHES.curry_green = bowl({
  surf: '.12*fbm(vec3(q*1.0,7.))', near: `float cd=min(min(length(p.xz-vec2(-1.4,-.4))-.8,length(p.xz-vec2(1.5,-1.))-.8),length(p.xz-vec2(.5,1.5))-.8);d-=.13*smoothstep(.6,-.1,cd);`,
  mat: `float w=fbm(p*2.6);float s=smoothstep(.55,.8,fbm(p*5.+3.));M.c=mix(vec3(.060,.115,.012),vec3(.125,.205,.026),w);M.c=mix(M.c,vec3(.032,.070,.008),s*.7);M.ro=.2;M.f0=.045;M.ss=.08;`,
  bump: `return .10*fbm(p*3.4)+.02*fbm(p*9.);`, coat: `if(m==COCO){M.c=mix(M.c,vec3(.10,.16,.02),.85*smoothstep(.35,.7,fbm(p*1.5))+.5*smoothstep(3.0,2.6,p.y));}`,
  items: cubes([[-1.5, 2.80, -.5, .4, .1, .72], [1.6, 2.78, -1.1, 1.0, -.12, .70], [.5, 2.78, 1.6, .2, .1, .72], [-1.7, 2.70, 1.7, .9, .1, .55]], 'COCO') + obj('cap(q,.9,.15)', [.2, 2.75, -.4], [.6, 0, 0], 'CHILI'),
});
DISHES.dal = bowl({
  surf: '.07*fbm(vec3(q*1.2,2.))',
  mat: `vec3 ov=vor(vec3(p.x*.75+ns2(p.xz)*.8,3.,p.z*.75+ns2(p.zx+4.)*.8));float g=smoothstep(.52,.40,ov.x);float w=fbm(p*2.4),l=smoothstep(.5,.8,vor(p*3.4).z);M.c=mix(vec3(.70,.36,.030),vec3(.80,.48,.075),w);M.c=mix(M.c,vec3(.86,.60,.16),l*.35);M.c=mix(M.c,vec3(.62,.24,.008),g*.75);M.ro=mix(.30,.04,g);M.f0=.045;M.ss=.16;`,
  bump: `vec3 ov=vor(vec3(p.x*.75+ns2(p.xz)*.8,3.,p.z*.75+ns2(p.zx+4.)*.8));float g=smoothstep(.52,.40,ov.x);return mix(.05*fbm(p*3.)+.03*sqrt(max(0.,.3-vor(p*vec3(3.4,1.5,3.4)).x)),.01,g);`,
  seeds: .28, cori: .16, coat: null,
  items: obj('cap(vec3(q.x,q.y,q.z-.18*q.x*q.x),1.2,.16)', [.6, 2.75, -.2], [.5, 0, 0], 'CHILI') + leaves([[-.9, 2.74, .5, .8, 1.15, .08], [-.4, 2.74, -1.2, -.5, 1.0]]),
});
DISHES.curd = bowl({
  surf: '.16*smoothstep(1.7,1.2,abs(length(q-vec2(1.2,1.5))-.9))*-1.*step(0.,q.x+q.y)+.05*sin(q.x*1.2+q.y*.7)', coat: null, spp: 500,
  surf: '(-.42*exp(-dot(q-vec2(1.4,1.2),q-vec2(1.4,1.2))*.55)+.10*exp(-pow(length(q-vec2(1.4,1.2))-1.75,2.)*5.)+.035*sin(q.x*1.7-q.y))',
  mat: `M.c=vec3(.92,.895,.835);M.ro=.16;M.f0=.045;M.ss=.35;`, bump: `return .014*fbm(p*3.)+.012*smoothstep(.3,.1,vor(p*2.2).x);`,
});
DISHES.payasam = bowl({
  surf: '.02*sin(q.x*1.7+q.y)', coat: null, lib: ``,
  mat: `float w=fbm(p*1.2);vec2 q=p.xz+1.2*vec2(ns2(p.xz*.8),ns2(p.zx*.8+7.));float st=1.;for(int i=0;i<4;i++){float an=float(i)*.83;vec2 u=rot(an)*q;float k=u.y*2.1+float(i)*.37;st=min(st,abs(fract(k)-.5)*2.+step(.55,ns(vec3(floor(k),u.x*.5,float(i)*3.)))*2.);}
    M.c=mix(vec3(.82,.63,.36),vec3(.88,.72,.46),w);M.c=mix(M.c,vec3(.93,.82,.60),smoothstep(.30,.12,st)*.8);M.ro=.10;M.f0=.045;M.ss=.25;`,
  bump: `vec2 q=p.xz+1.2*vec2(ns2(p.xz*.8),ns2(p.zx*.8+7.));float st=1.;for(int i=0;i<4;i++){vec2 u=rot(float(i)*.83)*q;float k=u.y*2.1+float(i)*.37;st=min(st,abs(fract(k)-.5)*2.+step(.55,ns(vec3(floor(k),u.x*.5,float(i)*3.)))*2.);}return .05*smoothstep(.36,.0,st);`,
  items: [[-1.2, 2.66, .4, .5], [.7, 2.66, -.9, 1.8], [1.4, 2.64, 1.2, 2.9], [-.4, 2.64, 2.0, 4.], [-1.7, 2.63, -1.4, 5.]].map(([x, y, z, a], i) => obj('cashew(q)', [x, y, z], [a, .05, 0], 'CASHEW', i / 5)).join('')
    + [[.1, 2.62, .5], [2.2, 2.62, -.6], [-2.3, 2.62, 1.2], [.2, 2.62, -2.2]].map(([x, y, z], i) => obj('ell(q,vec3(.42,.30,.32))-.04*sin(q.x*9.)*sin(q.z*11.)', [x, y, z], [i, 0, 0], 'F(1)')).join('')
    + sprinkleCall('saff'),
  mat2: `else if(m<1.5){M.c=vec3(.20,.055,.016);M.ro=.22;M.ss=.1;}else M.c=vec3(.55,.10,.01);`,
});
function sprinkleCall(n) { return `${n}(p);`; }
const CASHEWLIB = `float cashew(vec3 q){float a=clamp(atan(q.x,q.z+.42),-1.35,1.35);vec3 c=vec3(sin(a)*.62,0.,cos(a)*.62-.42);return (length((q-c)*vec3(1.,1.12,1.))-.235-.05*cos(a*1.3))*.9;}\n`;
const SAFF = sprinkle('saff', { H: 'S', cell: 1.0, prob: .35, R: 3.6, shape: 'cap(vec3(q.x,q.y,q.z-.3*q.x*q.x),.32,.025)', mat: 'F(2)', seed: 21, lift: .02 });
DISHES.payasam.lib = DISHES.payasam.lib + CASHEWLIB + SAFF;
DISHES.jamun = bowl({
  surf: '-.15', coat: null, top: 5.2,
  mat: `float w=fbm(p*1.2);M.c=mix(vec3(.38,.135,.012),vec3(.50,.20,.02),w);M.ro=.03;M.f0=.05;M.ss=.35;`, bump: `return .006*fbm(p*2.);`,
  near: `float cd=min(min(length(p.xz-vec2(-1.55,.75))-1.62,length(p.xz-vec2(1.6,.95))-1.6),length(p.xz-vec2(.1,-1.75))-1.6);d-=.16*smoothstep(.35,-.05,cd);`,
  items: obj('length(q)-1.72-.035*fbm(q*1.6)', [-1.6, 2.75, .75], 0, 'F(1)', .1) + obj('length(q)-1.70-.035*fbm(q*1.6+4.)', [1.75, 2.72, .95], 0, 'F(1)', .5) + obj('length(q)-1.70-.035*fbm(q*1.6+8.)', [.1, 2.78, -1.95], 0, 'F(1)', .9)
    + obj('ell(q,vec3(.34,.05,.13))', [-1.3, 4.47, .9], [.6, .1, .1], 'F(2)') + obj('ell(q,vec3(.30,.05,.12))', [-1.75, 4.45, .6], [2, .05, 0], 'F(2)') + obj('ell(q,vec3(.32,.05,.13))', [.3, 4.46, -1.8], [1.1, 0, .1], 'F(2)') + obj('ell(q,vec3(.32,.05,.13))', [1.6, 4.42, 1.1], [2.7, 0, .05], 'F(2)'),
  mat2: `else if(m<1.5){float w=fbm(p*1.7+a*7.);M.c=mix(vec3(.16,.036,.008),vec3(.30,.085,.016),smoothstep(.3,.75,w));M.ro=.10;M.f0=.05;M.ss=.12;}else{M.c=mix(vec3(.34,.42,.08),vec3(.55,.58,.2),fbm(p*5.));M.ro=.5;}`,
  bump2: `else if(m<1.5)return .03*fbm(p*5.);`,
});
const chut = (o) => bowl({ k: .86, coat: null, surf: '.10*fbm(vec3(q*1.1,1.))+.10*exp(-dot(q-vec2(-.6,.4),q-vec2(-.6,.4))*.5)', ...o });
const TEMPER = leaves([[-.8, 2.90, .3, .6, 1.25, .08], [.5, 2.86, -.5, -.7, 1.15, 0], [.7, 2.82, 1.2, 2.2, 1.0]]);
DISHES.chutney_white = chut({
  mat: `float w=fbm(p*3.);float oilr=smoothstep(.5,.3,vor(vec3(p.xz*.8+3.,1.)).x);M.c=mix(vec3(.88,.845,.74),vec3(.80,.755,.62),w);M.c=mix(M.c,vec3(.74,.58,.24),oilr*.45);M.ro=mix(.32,.08,oilr);M.f0=.045;M.ss=.2;`,
  bump: `return .09*fbm(p*4.5)+.03*ns(p*13.);`, seeds: .5, items: TEMPER + obj('cap(vec3(q.x,q.y,q.z-.2*q.x*q.x),1.1,.17)', [-.4, 2.84, 1.7], [.2, 0, 0], 'CHILI'),
});
DISHES.chutney_green = chut({
  mat: `float w=fbm(p*3.4);M.c=mix(vec3(.13,.27,.035),vec3(.27,.42,.085),w);M.c=mix(M.c,vec3(.045,.12,.012),smoothstep(.62,.8,fbm(p*7.))*.8);M.ro=.24;M.f0=.045;M.ss=.12;`,
  bump: `return .10*fbm(p*4.5)+.03*ns(p*12.);`, seeds: .14, items: leaves([[-.3, 2.90, .2, .6, 1.2, .08], [.7, 2.86, .5, -.5, 1.1, 0]]),
});
DISHES.chutney_red = chut({
  mat: `float w=fbm(p*3.);vec3 v=vor(p*4.);M.c=mix(vec3(.44,.060,.010),vec3(.62,.150,.028),w);M.c=mix(M.c,vec3(.78,.42,.12),step(.90,v.z)*smoothstep(.3,.15,v.x)*.8);M.ro=.17;M.f0=.045;M.ss=.1;`,
  bump: `return .11*fbm(p*4.)+.03*ns(p*11.);`, seeds: .32, items: leaves([[-.5, 2.92, .5, 2.6, 1.2, .08], [.3, 2.88, -.4, .4, 1.1, 0]]),
});
DISHES.porridge = bowl({
  surf: '.07*fbm(vec3(q*.9,1.))+.05*sin(length(q-vec2(.5,.3))*2.4)', coat: null,
  mat: `float w=fbm(p*2.);vec3 v=vor(p*3.6);M.c=mix(vec3(.50,.36,.245),vec3(.62,.48,.345),w);M.c=mix(M.c,vec3(.72,.60,.46),step(.6,v.z)*smoothstep(.45,.25,v.x)*.6);M.ro=.20;M.f0=.045;M.ss=.2;`,
  bump: `vec3 v=vor(p*3.6);return .05*fbm(p*3.)+.07*sqrt(max(0.,.25-v.x*v.x));`,
  items: obj('ell(q,vec3(.5,.42,.46))', [-1.1, 2.66, .8], 0, 'ONION') + obj('ell(q,vec3(.45,.4,.42))', [.0, 2.66, 1.5], 0, 'ONION') + obj('tor(q,.42,.13)', [1.2, 2.72, -.4], [0, .1, .1], 'GREENCH') + obj('tor(q,.36,.12)', [.5, 2.72, .4], [0, -.1, .1], 'GREENCH') + leaves([[-.8, 2.76, -1.1, .5, 1.1, .05]]),
});

// ================= rice family and other piles =================
const moundH = (R, H, pw = 1.08, lump = 1) => `float H(vec2 q){float r=length(q*vec2(1.,1.08));float a=atan(q.y,q.x);r+=${f(R * .055 * lump)}*sin(a*3.+1.)+${f(R * .035 * lump)}*sin(a*5.+3.)+${f(.18 * lump)}*sin(q.x*2.1)*sin(q.y*1.8);float t=r/${f(R)};return ${f(H)}*(1.-smoothstep(-.35,${f(pw)},t))-.22+.10*sin(q.x*1.7+q.y)*sin(q.y*2.1);}\n`;
const onH = (list, fn) => list.map(fn).join(''); // items ride on H: y given as offset
const at = (expr, x, z, dy, r, mat, aux) => `{float hy=H(vec2(${f(x)},${f(z)}));vec3 o_=vec3(${f(x)},hy+${f(dy)},${f(z)});vec3 q=p-o_;if(length(q)<gD+4.){${r[0] ? `q.xz=rot(${f(r[0])})*q.xz;` : ''}${r[1] ? `q.xy=rot(${f(r[1])})*q.xy;` : ''}${r[2] ? `q.yz=rot(${f(r[2])})*q.yz;` : ''}U(${expr},${mat},${f(aux || 0)});}}\n`;
const GR = 'ell(q,vec3(.35+.06*s.z,.098,.104))';
const seedsH = (prob, R) => sprinkle('seeds', { H: 'H', cell: .8, prob, R, shape: SEEDSH, mat: 'SEED', seed: 11, lift: .16, top: .3 });
const coriH = (prob, R) => sprinkle('cori', { H: 'H', cell: 1.0, prob, R, shape: CORISH, mat: 'CORI', seed: 47, lift: .20, top: .4 });
const clv = (x, z, ry, L = 1.2, dy = .24, rz = .1) => at(`leafS(q,${f(L)},${f(L * .36)})`, x, z, dy, [ry, rz, .1], 'CLEAF', Math.abs(x * .37) % 1);

DISHES.colourrice = {
  target: [0, 1, 0], bound: [8.6, 5, 8.4], step: .72,
  lib: moundH(7.3, 4.2) + CASHEWLIB + pile('grains', { H: 'H', cell: .36, layers: 3, shape: GR, mat: 'F(0)', dy: .12, tilt: 1.3, jy: .16, sink: .2 }) + seedsH(.34, 6) + sprinkle('nut', { H: 'H', cell: 1.9, prob: .5, R: 5.4, shape: 'ell(q,vec3(.46,.30,.30))', mat: 'F(1)', seed: 5, lift: .2, top: .6 }),
  scene: `grains(p);seeds(p);nut(p);` + clv(-1.6, 1.2, .5) + clv(.9, 2.2, -.7, 1.1) + clv(1.6, -.8, .2) + clv(-2.6, 3.0, 2.2, 1.0) + at('cap(vec3(q.x,q.y,q.z-.18*q.x*q.x),1.4,.20)', .0, .6, .28, [-.4, .12, 0], 'CHILI') + at('cap(vec3(q.x,q.y,q.z-.2*q.x*q.x),1.1,.18)', 2.8, 2.2, .26, [.9, -.2, 0], 'CHILI'),
  mat: `if(m<.5){M.c=mix(vec3(.86,.60,.055),vec3(.80,.47,.025),a);M.c=mix(M.c,vec3(.86,.72,.25),step(.85,a)*.6);M.ro=.27;M.f0=.045;M.ss=.12;}else{M.c=mix(vec3(.58,.27,.10),vec3(.40,.15,.05),a);M.ro=.35;M.ss=.05;}`,
};
DISHES.biryani = {
  target: [0, 1, 0], bound: [8.7, 6, 8.4], step: .70,
  lib: moundH(7.4, 4.0) + pile('grains', { H: 'H', cell: .42, layers: 3, shape: 'ell(vec3(q.x,q.y-.12*q.x*q.x,q.z),vec3(.56+.08*s.z,.082,.088))', mat: 'F(0)', dy: .13, tilt: 1.2, jy: .18, sink: .2, top: .45 }) + coriH(.26, 6)
    + sprinkle('fon', { H: 'H', cell: 1.15, prob: .5, R: 5.8, shape: '(length(vec2(length(q.xz-vec2(0,-.4))-.5,q.y))-.055+max(0.,-q.z*.3))*.8', mat: 'F(2)', seed: 5, lift: .24, top: .5 }),
  scene: `grains(p);cori(p);fon(p);` + at('smin(ell(q,vec3(1.75,1.15,1.25)),ell(q-vec3(1.2,.1,.2),vec3(1.2,.85,.9)),.5)-.10*fbm(q*1.8)', -1.7, .6, .75, [.35, .12, 0], 'F(1)') + at('ell(q,vec3(1.45,.95,1.05))-.10*fbm(q*1.8)', 2.2, 1.6, .6, [-.6, -.1, 0], 'F(1)')
    + at('max(ell(q,vec3(1.55,1.15,1.15)),q.y-.12)', 1.3, -2.0, .6, [.3, 0, .55], 'EGGW') + at('ell(q-vec3(-.1,.08,0),vec3(.72,.16,.70))', 1.3, -2.0, .6, [.3, 0, .55], 'EGGY') + clv(-.4, 3.1, .4, 1.1),
  mat: `if(m<.5){M.c=mix(vec3(.80,.57,.28),vec3(.76,.36,.055),smoothstep(.42,.58,fbm(p*.55+2.)+.25*(a-.5)));M.c=mix(M.c,vec3(.88,.80,.64),step(.70,a)*.8);M.ro=.3;M.f0=.045;M.ss=.1;}
    else if(m<1.5){float w=fbm(p*2.2);M.c=mix(vec3(.24,.055,.012),vec3(.46,.145,.03),w);M.ro=.20;M.f0=.05;M.ss=.05;}else{M.c=vec3(.20,.065,.018);M.ro=.3;}`,
  bump: `if(m>.5&&m<1.5)return .13*fbm(p*vec3(3.,3.,6.));`,
};
DISHES.curdrice = {
  target: [0, .9, 0], bound: [7.9, 4.6, 7.6], step: .72,
  lib: moundH(6.6, 3.6, 1.08, .8) + pile('grains', { H: 'H', cell: .42, layers: 2, shape: 'ell(q,vec3(.36,.13,.14))', mat: 'F(0)', dy: .10, tilt: .8, sink: -.02 }) + seedsH(.42, 5) + coriH(.30, 5)
    + sprinkle('pom', { H: 'H', cell: 1.5, prob: .55, R: 4.8, shape: 'length(q*vec3(1.,1.,1.2))-.24', mat: 'F(1)', seed: 5, lift: .22, top: .5 }),
  scene: `grains(p);float hq=H(p.xz);U(smin(gD,(p.y-hq-.02)*.6,.10),F(0),.5);seeds(p);cori(p);pom(p);` + clv(-1.0, 1.0, .5) + clv(.9, .4, -.6) + clv(.2, 2.4, 2.4, 1.1) + at('cap(vec3(q.x,q.y,q.z-.18*q.x*q.x),1.2,.18)', -.4, -.8, .28, [.3, .1, 0], 'CHILI'),
  mat: `if(m<.5){M.c=vec3(.91,.885,.82);M.ro=.20;M.f0=.045;M.ss=.25;}else{M.c=vec3(.42,.012,.022);M.ro=.08;M.f0=.05;M.ss=.12;}`, bump: `if(m<.5)return .03*fbm(p*4.);`,
};
DISHES.pongal = {
  target: [0, .9, 0], bound: [7.9, 4.8, 7.6], step: .72,
  lib: moundH(6.7, 3.9, 1.06, .8) + CASHEWLIB + pile('grains', { H: 'H', cell: .40, layers: 2, shape: 'ell(q,vec3(.31,.135,.145))', mat: 'F(0)', dy: .10, tilt: .9, sink: 0 }) + sprinkle('seeds', { H: 'H', cell: .95, prob: .42, R: 5.2, shape: 'length(q)-.13-.01*ns(q*20.)', mat: 'SEED', seed: 11, lift: .18, top: .3 }),
  scene: `grains(p);float hq=H(p.xz);U(smin(gD,(p.y-hq)*.6,.09),F(0),.5);seeds(p);` + [[-1.5, .9, .5], [.8, 1.6, 2], [1.5, -.6, 3.4], [-.4, -1.0, 5], [-2.4, 2.8, 1.2]].map(([x, z, a], i) => at('cashew(q)', x, z, .28, [a, .2, .1], 'CASHEW', i / 5)).join('') + clv(.1, .5, .5, 1.25) + clv(-1.0, 2.4, -.6) + clv(2.4, 1.4, .9, 1.1),
  mat: `float g=smoothstep(.45,.62,fbm(p*.6+3.));M.c=mix(vec3(.84,.66,.26),vec3(.78,.53,.13),a);M.c=mix(M.c,M.c*vec3(.93,.80,.45),g);M.ro=mix(.30,.08,g);M.f0=.045;M.ss=.18;`, bump: `return .03*fbm(p*4.);`,
};
DISHES.upma = {
  target: [0, .9, 0], bound: [7.9, 4.8, 7.6], step: .72,
  lib: moundH(6.6, 3.8, 1.06, .9) + CASHEWLIB + pile('grains', { H: 'H', cell: .30, layers: 3, shape: 'length(q*vec3(1.,1.2,1.1))-.115-.05*s.x', mat: 'F(0)', dy: .10, jy: .16, sink: .06 }) + seedsH(.30, 5.4)
    + sprinkle('car', { H: 'H', cell: 1.25, prob: .5, R: 5.3, shape: 'box(q,vec3(.24,.22,.23),.05)', mat: 'CARROT', seed: 5, lift: .16, top: .5 }) + sprinkle('pea', { H: 'H', cell: 1.45, prob: .5, R: 5.3, shape: 'length(q)-.30', mat: 'PEA', seed: 9, lift: .15, top: .5 }),
  scene: `grains(p);seeds(p);car(p);pea(p);` + clv(-.9, .9, .4, 1.25) + clv(1.2, 1.6, -.7) + clv(.8, -.9, 2.2) + [[-2.0, 2.2, .5], [2.2, .2, 2], [.2, 3.0, 3.4]].map(([x, z, a], i) => at('cashew(q)', x, z, .25, [a, .2, .1], 'CASHEW', i / 5)).join(''),
  mat: `M.c=mix(vec3(.84,.72,.47),vec3(.76,.60,.33),a);M.ro=.38;M.f0=.04;M.ss=.12;`,
};
DISHES.poriyal = {
  target: [0, .7, 0], bound: [7.2, 4, 7], step: .70,
  lib: moundH(6.0, 3.1, 1.08, 1) + pile('beans', { H: 'H', cell: .62, layers: 3, shape: 'mix(cyl(q.yxz,.21,.24+.1*s.z,.05)+.03*smoothstep(.12,.0,length(q.yz)),box(q,vec3(.23,.21,.22),.05),step(.76,r.w))', mat: 'F(0)', dy: .2, tilt: 2.2, jy: .25, sink: .3, top: .6, fillMat: 'F(1)' }) + seedsH(.35, 5)
    + sprinkle('coco', { H: 'H', cell: .55, prob: .62, R: 5.2, shape: 'cap(vec3(q.x,q.y-.5*q.x*q.x,q.z),.22,.035)', mat: 'COCO', seed: 21, lift: .36, top: .6 }),
  scene: `beans(p);seeds(p);coco(p);` + clv(-1.1, .7, .5, 1.2, .45) + clv(1.0, 1.5, -.6, 1.1, .45) + at('cap(vec3(q.x,q.y,q.z-.2*q.x*q.x),1.0,.17)', .8, -.7, .45, [.3, .1, 0], 'CHILI'),
  mat: `if(m>.5)M.c=vec3(.06,.12,.02);else if(a>.76)M.c=vec3(.80,.24,.025);else M.c=mix(vec3(.10,.24,.022),vec3(.24,.38,.06),a/.76);M.ro=.24;M.f0=.045;M.ss=.08;`,
};
DISHES.sundal = {
  target: [0, .7, 0], bound: [7.2, 4.3, 7], step: .72,
  lib: moundH(6.0, 3.2, 1.08, .9) + pile('peas', { H: 'H', cell: 1.02, layers: 3, jit: .45, shape: 'chick(q)-.03*s.x', mat: 'F(0)', dy: .45, jy: .2, tilt: 3., sink: .7, top: .9, lift: .0 }).replace(/^/, `float chick(vec3 q){float d=length(q*vec3(1.,1.08,1.05))-.50;d=smin(d,length(q-vec3(.46,.05,0))-.15,.22);d+=.055*smoothstep(.16,.0,abs(q.z))*smoothstep(-.1,.4,q.x);return d*.9;}\n`) + seedsH(.4, 5)
    + sprinkle('coco', { H: 'H', cell: .9, prob: .6, R: 5.0, shape: 'box(vec3(q.x,q.y-.3*q.x*q.x,q.z),vec3(.42,.035,.10),.03)', mat: 'COCO', seed: 21, lift: .62, top: .9 }),
  scene: `peas(p);seeds(p);coco(p);` + clv(-1.2, .8, .5, 1.25, .75) + clv(1.0, 1.7, -.6, 1.1, .7) + clv(1.3, -.9, .2, 1.1, .7) + at('cap(vec3(q.x,q.y,q.z-.2*q.x*q.x),1.1,.18)', -.4, -1.0, .75, [.2, .1, 0], 'CHILI'),
  mat: `M.c=mix(vec3(.72,.46,.17),vec3(.82,.60,.29),a);M.c*=.85+.3*fbm(p*3.);M.ro=.26;M.f0=.045;M.ss=.12;`, bump: `return .03*fbm(p*4.);`,
};
DISHES.nuts = {
  target: [0, .6, 0], bound: [6.6, 4, 6.4], step: .66,
  lib: moundH(5.4, 2.6, 1.08, .8) + CASHEWLIB + `float almond(vec3 q){float t=q.x*.55;q.z*=1.+.55*t;q.y*=1.+.3*t;return ell(q,vec3(1.05,.40,.62))*.8;}\n` + pile('nt', { H: 'H', cell: 1.55, layers: 3, jit: .5, shape: '(r.w<.42?almond(q):(r.w<.78?cashew(q/1.35)*1.35:ell(q,vec3(.62,.42,.42))))', mat: 'F(0)', dy: .55, jy: .3, tilt: 1.4, sink: .9, top: 1.2, lift: .1 }),
  scene: `nt(p);`,
  mat: `float w=fbm(p*2.4);if(a<.42){M.c=mix(vec3(.30,.105,.032),vec3(.46,.19,.065),w);M.ro=.45;}else if(a<.78){M.c=mix(vec3(.84,.65,.38),vec3(.72,.46,.20),smoothstep(.45,.8,w));M.ro=.36;M.ss=.12;}else{M.c=mix(vec3(.46,.12,.06),vec3(.60,.24,.12),w);M.ro=.42;}M.f0=.04;`,
  bump: `return .05*ns(p*vec3(5.,5.,5.))+.02*ns(p*13.);`,
};
DISHES.fruit_berries = { // black grapes
  target: [0, 1, 0], bound: [6.4, 4.6, 6.6], step: .8,
  lib: '', scene: (() => {
    const R = rng(12), out = []; const add = (x, y, z, i) => out.push(obj(`ell(q,vec3(${f(.98 + R() * .12)},.93,.93))`, [x, y, z], [R() * 3, R() - .5, 0], 'F(0)', R()));
    for (const [y, sc, n] of [[.95, 1, 5], [2.35, .66, 4]]) for (let j = -n; j <= n; j++) for (let i = -n; i <= n; i++) { const x = (i + (j & 1) * .5) * 1.86, z = j * 1.62; const zz = z / 5.4, w = 4.7 * (1 - .55 * Math.max(0, zz) - .15 * Math.max(0, -zz)) * sc; if (Math.abs(x) < w && Math.abs(z) < 5.2 * sc) add(x + (R() - .5) * .3 + (y > 2 ? .4 : 0), y + (R() - .5) * .3, z + (R() - .5) * .3 - .2); }
    return out.join('') + obj('cap(vec3(q.x,q.y-.1*sin(q.x*2.),q.z),1.7,.14+.05*ns(q*4.))', [.3, 3.1, -4.0], [1.35, -.35, 0], 'F(1)');
  })(),
  mat: `if(m<.5){float bl=fbm(p*1.6+a*5.);M.c=mix(vec3(.050,.010,.040),vec3(.13,.018,.050),a);M.c=mix(M.c,vec3(.22,.20,.32),smoothstep(.45,.8,bl)*.42*sat(n.y+.3));M.ro=mix(.13,.40,smoothstep(.4,.8,bl));M.f0=.045;M.ss=.12;}else{M.c=vec3(.26,.24,.07);M.ro=.5;}`,
};
DISHES.salad = {
  target: [0, .8, 0], bound: [7.6, 4.2, 7.2], step: .7,
  lib: moundH(6.2, 1.9, 1.08, .8) + `float cuc(vec3 q,float r){return cyl(q,r,.17,.05);}
   float wedge(vec3 q){float d=ell(q,vec3(1.75,1.0,.95));return max(d,abs(q.z)*.85+q.y*.5-.30);}
   float lett(vec3 q,float s){float a=atan(q.z,q.x),r=length(q.xz);float h=.35*s*(r/(2.4*s))*(r/(2.4*s))*2.+.28*sin(a*7.+s)*smoothstep(.8,2.4,r)+.14*sin(a*17.)*smoothstep(1.4,2.5,r);return max(abs(q.y-h)-.035,r-2.5*s-.18*sin(a*9.))*.45;}\n`,
  scene: obj('lett(q,1.2)', [-2.6, .5, -1.6], [.3, 0, .1], 'F(3)', .2) + obj('lett(q,1.15)', [2.6, .5, -1.0], [2.0, -.1, 0], 'F(3)', .6) + obj('lett(q,1.1)', [.0, .4, 2.0], [4.0, 0, -.1], 'F(3)', .9)
    + [[-2.6, 1.6, .9, .35, .2], [-1.1, 1.75, 2.1, -.2, .35], [.6, 1.65, 2.9, .1, .45], [2.9, 1.5, 1.2, -.4, .3], [-.9, 2.0, -1.9, .3, .1], [1.0, 2.35, -.6, -.15, .3]].map(([x, y, z, rz, rx], i) => obj('cuc(q,1.35)', [x, y, z], [i, rz, rx], 'F(0)', i / 6)).join('')
    + obj('wedge(q)', [-.6, 2.6, .5], [.5, 0, .2], 'F(1)') + obj('wedge(q)', [2.3, 2.3, .4], [-.8, .1, -.2], 'F(1)') + obj('wedge(q)', [-3.4, 1.9, -1.1], [1.2, .1, .2], 'F(1)')
    + obj('cyl(q,.75,.14,.05)', [.4, 2.35, 1.9], [0, .2, .5], 'CARROT') + obj('cyl(q,.7,.14,.05)', [-2.4, 2.4, 2.3], [0, .3, .4], 'CARROT') + obj('cyl(q,.72,.14,.05)', [2.0, 2.2, -2.2], [0, -.2, .3], 'CARROT')
    + obj('tor(q,1.05,.10)', [.9, 2.75, .9], [0, .25, .25], 'F(2)') + obj('tor(q,.85,.09)', [-1.9, 2.75, -.3], [0, -.3, .2], 'F(2)'),
  mat: `if(m<.5){vec3 q=p;float e=0.;M.c=vec3(.62,.72,.34);float ny=abs(n.y);M.c=mix(vec3(.05,.15,.025),M.c,smoothstep(.55,.75,ny));M.c*=.9+.2*fbm(p*3.);M.ro=.14;M.ss=.22;}
    else if(m<1.5){M.c=mix(vec3(.66,.045,.015),vec3(.74,.17,.05),smoothstep(.4,.7,fbm(p*1.8)));M.ro=.10;M.ss=.18;}else if(m<2.5){M.c=mix(vec3(.44,.08,.20),vec3(.82,.66,.70),smoothstep(.35,.6,fbm(p*3.)));M.ro=.14;M.ss=.2;}
    else{float r=fbm(p*1.2);M.c=mix(vec3(.12,.27,.025),vec3(.32,.46,.09),r);M.ro=.32;M.tl=.35;}M.f0=.045;`,
  bump: `if(m<.5)return .03*smoothstep(.3,.1,vor(p*2.6).x);if(m>2.5)return .05*fbm(p*4.);return 0.;`,
};
DISHES.powder = {
  target: [0, .7, 0], bound: [6.4, 4, 6.2], step: .7,
  lib: `float H(vec2 q){float r=length(q)+.25*sin(atan(q.y,q.x)*4.)+.35*ns2(q*.9);float c=3.4-.62*r;return max(smin(c,2.75,.8),-.3+0.*r)-max(r-5.2,0.)*.5+.06*fbm(vec3(q*2.4,1.));}\n` + sprinkle('gran', { H: 'H', cell: .30, prob: .8, R: 5.9, shape: 'length(q)-.045-.06*s.x*s.x', mat: 'F(0)', seed: 5, lift: .0, top: .15 }),
  scene: `gran(p);U((p.y-H(p.xz))*.7,F(0),.5);`,
  mat: `float w=fbm(p*2.);M.c=mix(vec3(.56,.20,.045),vec3(.68,.31,.085),w);vec3 v=vor(p*9.);M.c=mix(M.c,vec3(.30,.045,.012),step(.80,v.z)*.8);M.c=mix(M.c,vec3(.84,.60,.30),step(v.z,.14)*.7);M.ro=.8;M.f0=.02;`,
  bump: `return .05*ns(p*9.)+.05*ns(p*17.);`,
};

// ================= breads and griddle foods =================
DISHES.uttapam = {
  target: [0, .4, 0], bound: [8.6, 2.6, 8.4], step: .68,
  lib: `float H(vec2 q){float a=atan(q.y,q.x),r=length(q);float R=7.7+.18*sin(a*3.)+.14*sin(a*7.+2.)+.12*ns2(vec2(a*6.,3.));float e=sat((R-r)/1.0);return 1.02*sqrt(e*(2.-e))-.02+.05*sin(q.x*.8+q.y*.5)-step(R,r)*2.;}\n`
    + sprinkle('on', { H: 'H', cell: .95, prob: .72, R: 6.6, shape: 'max(abs(length(q.xz-vec2(0,-.55))-.62)-.10,abs(q.y)-.055+max(0.,-q.z-.05)*.6)*.75', mat: 'F(1)', seed: 5, lift: .05, top: .3, tilt: .5 })
    + sprinkle('tm', { H: 'H', cell: 1.35, prob: .55, R: 6.3, shape: 'box(q,vec3(.33,.12,.27),.10)', mat: 'TOMATO', seed: 9, lift: .06, top: .35, tilt: .5 })
    + sprinkle('gc', { H: 'H', cell: 1.7, prob: .5, R: 6.2, shape: '(length(vec2(length(q.xz)-.21,q.y))-.075)', mat: 'GREENCH', seed: 31, lift: .07, top: .3, tilt: .5 })
    + sprinkle('cori', { H: 'H', cell: .95, prob: .55, R: 6.6, shape: CORISH, mat: 'CORI', seed: 47, lift: .10, top: .3 }),
  scene: `U((p.y-H(p.xz))*.62,F(0));on(p);tm(p);gc(p);cori(p);`,
  mat: `if(m<.5){float r=length(p.xz);float w=fbm(p*.9);float v=vor(vec3(p.xz*2.2,1.)).x;float br=.20+.75*(w-.42)+.75*smoothstep(6.3,7.8,r)+.18*smoothstep(.5,.15,v);vec3 c=mix(vec3(.87,.74,.50),vec3(.76,.44,.14),smoothstep(.2,.55,br));c=mix(c,vec3(.40,.13,.03),smoothstep(.55,1.05,br));M.c=c;M.ro=.36;M.f0=.045;M.ss=.12;}
    else{M.c=mix(vec3(.70,.30,.38),vec3(.86,.70,.62),smoothstep(.3,.6,fbm(p*2.+a*5.)));M.c=mix(M.c,vec3(.45,.17,.04),smoothstep(.6,.8,fbm(p*3.))*.7);M.ro=.22;M.ss=.12;}`,
  bump: `if(m<.5){vec3 v=vor(vec3(p.xz*2.6,1.));return -.07*smoothstep(.36,.08,v.x)*step(.3,v.z)-.03*smoothstep(.4,.1,vor(vec3(p.xz*6.,3.)).x)+.03*fbm(p*6.);}return 0.;`,
};
DISHES.vada = {
  target: [0, 1.3, 0], bound: [8, 4.8, 6], step: .62, spp: 450,
  lib: `float vd(vec3 q,float s){float a=atan(q.z,q.x);float R=2.25+.10*sin(a*2.+s)+.07*sin(a*5.+s*3.);vec2 c=vec2(length(q.xz)-R,q.y*1.08);float d=length(c)-1.30-.07*sin(a*3.+s*2.);
    d-=.16*(fbm(q*1.5+s*7.)-.5);if(d<.25){float n=1.-abs(ns(q*3.2+s*3.)*2.-1.);d-=.07*n*n;d+=.05*smoothstep(.3,.1,vor(q*3.+s).x);}return d;}`,
  scene: `{vec3 q=p-vec3(-3.4,1.28,-.5);U(vd(q,.4),F(0),0.);}{vec3 q=p-vec3(2.95,1.95,.75);q.xy=rot(-.30)*q.xy;q.yz=rot(.16)*q.yz;U(vd(q,2.1),F(0),1.);}`,
  mat: `float w=fbm(p*1.5+a*3.),h=fbm(p*5.);float k=.55*w+.45*h;M.c=mix(vec3(.22,.062,.012),vec3(.50,.185,.030),smoothstep(.30,.52,k));M.c=mix(M.c,vec3(.72,.38,.085),smoothstep(.52,.72,k));M.ro=mix(.24,.40,h);M.f0=.05;M.ss=.05;`,
  bump: `return .05*fbm(p*6.)+.025*ns(p*15.);`,
};
DISHES.chapati = {
  target: [0, .4, 0], bound: [9.2, 2.6, 9], step: .62,
  lib: `float ch(vec3 q,float s,float R){float a=atan(q.z,q.x),r=length(q.xz);float RR=R+.10*sin(a*3.+s)+.08*sin(a*7.+s*2.);
     float h=.16*sin(q.x*.55+s)*sin(q.z*.5+s*1.7)+.10*sin(q.x*1.1-q.z*.7+s)+.09*ns2(q.xz*1.4+s*9.);vec3 v=vor(vec3(q.xz*.55,s));h+=.16*smoothstep(.45,.1,v.x)*step(.45,v.z);h+=.12*smoothstep(R-1.4,R,r)*sin(a*5.+s*4.);
     return max(abs(q.y-h)-.075,r-RR)*.8;}
   float qf(vec3 q){float z=q.z;return 0.;}`,
  scene: `U(ch(p-vec3(.25,.22,-.15),1.3,8.1),F(0),.1);{vec3 q=p-vec3(-.25,.62,.05);U(ch(q,4.1,7.9),F(0),.5);}
    {vec3 q=p-vec3(-.1,1.02,.25);q.xz=rot(-.5)*q.xz;float r=length(q.xz-vec2(0,-2.6));float z=q.z+2.6;float t=smoothstep(0.,1.3,z);for(int i=0;i<2;i++){vec3 k=q;k.y-=float(i)*.24*t+.05;float h=.13*sin(k.x*.9+float(i))+.07*sin(k.z*1.4+k.x*.6)+.08*ns2(k.xz*1.6+float(i)*5.);U(max(max(abs(k.y-h)-.07,r-7.7-.12*sin(atan(k.x,z)*7.)+float(i)*.22),-z)*.7,F(0),.8+float(i)*.1);}
     float hf=.13*sin(q.x*.9)+.13;U(max(length(vec2(z,q.y-hf-.05))-.24,abs(q.x)-7.45)*.7,F(0),.8);}`,
  mat: `float s=floor(a*10.+.5);vec3 q=p+vec3(s*7.3,0.,s*3.1);float w=fbm(vec3(q.xz*.8,s)),w2=fbm(vec3(q.xz*3.,s));vec3 v=vor(vec3(q.xz*.95,s));vec3 v2=vor(vec3(q.xz*2.4,s+4.));
    float sp=smoothstep(.46,.10,v.x+.35*(w2-.5))*step(.42,v.z)+.65*smoothstep(.34,.08,v2.x+.2*(w2-.5))*step(.55,v2.z);
    vec3 c=mix(vec3(.80,.575,.315),vec3(.70,.45,.20),smoothstep(.35,.65,w));c=mix(c,vec3(.46,.20,.055),sat(sp)*.85);c=mix(c,vec3(.15,.055,.02),smoothstep(.75,1.3,sp)*.8);M.c=c;M.ro=.50;M.f0=.035;M.ss=.08;`,
  bump: `return .035*fbm(vec3(p.xz*3.,1.))+.018*fbm(vec3(p.xz*10.,2.));`,
};
DISHES.parotta = {
  target: [0, .7, 0], bound: [8.4, 3.6, 7.8], step: .5, spp: 480,
  lib: `float pr(vec3 q,float s,float R,out float ph){float a=atan(q.z,q.x),r=length(q.xz);float k=r*1.55+.55*(fbm(vec3(q.xz*.55,s))-.5)*2.6-a/6.2831853+s;ph=fract(k);float id=floor(k);
     float saw=pow(ph,1.6)*(1.-smoothstep(.90,1.,ph));float RR=R+.28*sin(a*4.+s)+.20*sin(a*9.+s*3.);float e=sat((RR-r)/1.1);
     float h=.95*sqrt(e*(2.-e))+.30*saw*(.6+.8*ns(vec3(a*3.,id,s)))+.16*fbm(vec3(q.xz*1.3,s))+.10*sin(a*13.+id*2.)*saw;return max((q.y-h),max(r-RR,-q.y))*.62;}`,
  scene: `float h1,h2;float d=pr(p-vec3(.7,.05,-.5),.3,7.0,h1);U(d,F(0),h1*.5);vec3 q=p-vec3(-.75,1.05,.35);q.xy=rot(.03)*q.xy;d=pr(q,1.7,6.7,h2);U(d,F(0),.5+h2*.499);`,
  mat: `float top=step(.5,a),ph=fract(a*2.);float w=fbm(p*1.1+top*5.),w2=fbm(p*vec3(3.4,2.,3.4));float br=.55*smoothstep(.25,.85,ph)*(1.-smoothstep(.93,1.,ph))+.75*(w-.45)+.45*(w2-.5);
    vec3 c=mix(vec3(.88,.70,.40),vec3(.78,.47,.155),smoothstep(.12,.42,br));c=mix(c,vec3(.47,.18,.035),smoothstep(.45,.85,br));M.c=c*(.72+.28*smoothstep(.0,.25,ph));M.ro=.27;M.f0=.045;M.ss=.08;`,
  bump: `return .06*fbm(p*4.)+.02*ns(p*13.);`,
};
DISHES.poori = {
  target: [0, 1.4, 0], bound: [8.9, 5, 7], step: .72,
  lib: `float po(vec3 q,float s,float R){float a=atan(q.z,q.x);float r=length(q.xz)/(R+.10*sin(a*3.+s)+.08*sin(a*5.+s*2.));float t=q.y>0.?2.0:.85;float e=pow(pow(r,2.7)+pow(abs(q.y)/t,2.1),1./2.35);float d=(e-1.)*min(t,1.7)*.62;
     d+=.16*(fbm(q*.55+s*3.)-.5);d+=.10*exp(-q.y*q.y*18.)*smoothstep(.75,1.,r)*-1.;vec3 v=vor(q*.9+s);d-=.10*smoothstep(.42,.1,v.x)*step(.55,v.z);return d;}`,
  scene: `U(po(p-vec3(-3.6,.95,-1.0),.6,4.75),F(0),.2);{vec3 q=p-vec3(3.4,1.45,1.0);q.xy=rot(-.17)*q.xy;q.yz=rot(.08)*q.yz;U(po(q,2.7,4.7),F(0),.8);}`,
  mat: `float w=fbm(p*.8+a*4.),w2=fbm(p*2.8);vec3 v=vor(p*.9+(a<.5?.6:2.7));float br=.75*(w-.4)+.4*(w2-.5)+.25;M.c=mix(vec3(.80,.50,.135),vec3(.66,.31,.050),smoothstep(.1,.5,br));M.c=mix(M.c,vec3(.40,.14,.02),smoothstep(.5,.85,br));M.ro=.22;M.f0=.05;M.ss=.12;`,
  bump: `return .035*fbm(p*3.)+.022*smoothstep(.35,.1,vor(p*4.).x);`,
};
// strands pressed or tossed: arcs about far centres, several layers
const strands = (name, o) => `void ${name}(vec3 p,float H,float sd){if(p.y-H>.5){U((p.y-H-.3)*.7,${o.mat});return;}float best=9.,id=0.;
  for(int l=0;l<${o.layers};l++){float fl=float(l);vec4 r=h4(ivec3(l,int(sd*10.),${o.seed || 4}));float an=r.x*6.283;vec2 c=vec2(cos(an),sin(an))*${f(o.off)}*(.35+.65*r.y);vec2 q=p.xz-c;q+=${f(o.warp)}*(vec2(ns(vec3(p.xz*.6,fl+sd)),ns(vec3(p.zx*.6,fl+sd+9.)))-.5);
   float R=length(q),t=atan(q.y,q.x);float k0=floor(R/${f(o.sp)});for(int j=-1;j<=1;j++){float k=k0+float(j)+.5;float hh=h11(k*3.7+fl*17.+sd);if(hh>${f(o.fillp)})continue;
    float y=H-fl*${f(o.dy)}+${f(o.wave)}*sin(t*R*${f(o.wf)}+hh*40.)+(hh-.5)*.12;float d=length(vec2(R-k*${f(o.sp)}+${f(o.sp * .3)}*sin(t*R*.9+hh*30.),p.y-y))-${f(o.r)};if(d<best){best=d;id=hh;}}}
  U(min(best,.35)*.8,${o.mat},id);U((p.y-H+${f(o.dy * o.layers * .75)})*.6,${o.mat},.0);}\n`;
DISHES.idiyappam = {
  target: [0, .8, 0], bound: [8.4, 4, 6.6], step: .72,
  lib: `float hI(vec2 q,float R){float r=length(q)/R;return 1.35*sqrt(max(0.,1.-pow(r,3.)))+.12*sin(q.x*1.6)*sin(q.y*1.4);}\n` + strands('st', { mat: 'F(0)', layers: 6, off: 5.2, sp: .27, r: .068, dy: .11, wave: .09, wf: .8, warp: 1.6, fillp: .80 }),
  scene: `{vec3 k=p;p-=vec3(-3.1,.0,-.9);float r=length(p.xz)-4.35-.25*ns2(p.xz*1.7);float g=gD;gD=1e4;st(p,hI(p.xz,4.7),1.);gD=max(gD,r);p=k;}
    {float d0=gD,m0=gM,a0=gA;vec3 q=p-vec3(3.05,.45,.9);q.xy=rot(-.13)*q.xy;float r=length(q.xz)-4.3-.25*ns2(q.xz*1.7+4.);gD=1e4;st(q,hI(q.xz,4.7),3.);gD=max(gD,r);if(d0<gD){gD=d0;gM=m0;gA=a0;}}`,
  mat: `M.c=mix(vec3(.88,.85,.77),vec3(.93,.91,.85),a)*(a==0.?.75:1.);M.ro=.34;M.f0=.04;M.ss=.12;`,
};
DISHES.noodles = {
  target: [0, .9, 0], bound: [8, 4.6, 7.8], step: .7,
  lib: moundH(6.6, 3.6, 1.05, .8) + strands('st', { mat: 'F(0)', layers: 6, off: 4.2, sp: .52, r: .150, dy: .20, wave: .26, wf: .55, warp: 3.4, fillp: .75 }) + sprinkle('car', { H: 'H', cell: 1.5, prob: .6, R: 5.4, shape: 'box(vec3(q.x,q.y-.15*q.x*q.x,q.z),vec3(.75,.07,.08),.04)', mat: 'CARROT', seed: 5, lift: .30, top: .6 })
    + sprinkle('cab', { H: 'H', cell: 1.7, prob: .6, R: 5.4, shape: 'box(vec3(q.x,q.y+.2*q.x*q.x,q.z),vec3(.8,.05,.12),.03)', mat: 'PEA', seed: 15, lift: .30, top: .6 }) + sprinkle('spr', { H: 'H', cell: 1.2, prob: .4, R: 5.4, shape: '(length(vec2(length(q.xz)-.2,max(abs(q.y)-.08,0.)))-.045)', mat: 'GREENCH', seed: 25, lift: .34, top: .6 }),
  scene: `float h=H(p.xz);st(p,h,1.);if(h<0.)gD=max(gD,-h*.8);car(p);cab(p);spr(p);`,
  mat: `float w=fbm(p*1.1);M.c=mix(vec3(.80,.50,.13),vec3(.62,.29,.055),w)*(.8+.3*a);M.ro=.18;M.f0=.045;M.ss=.12;`,
};
DISHES.puttu = {
  target: [0, 1.6, 0], bound: [8, 5.6, 5], step: .6,
  lib: `float pu(vec3 q,float L){float d=cyl(q.yxz,2.55,L,.22);d+=.10*(fbm(q*1.6)-.5);if(d<.3){vec3 v=vor(q*3.6);d-=.10*(.5-v.x);d-=.05*(.5-vor(q*8.).x);}return d;}`,
  scene: `vec3 q=p-vec3(-1.6,2.6,-.2);q.xz=rot(.28)*q.xz;U(pu(q,4.6),F(0),0.);q=p-vec3(5.1,2.5,1.3);q.xz=rot(.10)*q.xz;q.xy=rot(.06)*q.xy;U(pu(q,1.55),F(0),1.);
    ${[[4.0, .25, 3.6], [1.2, .2, 3.6], [-2.6, .22, 3.7], [6.6, .2, 3.4], [3.0, .16, 4.2]].map(([x, y, z], i) => obj(`length(q)-${f(y + .06)}-.08*ns(q*7.)`, [x, y, z], 0, 'F(0)', .3)).join('')}`,
  mat: `vec3 q=p-vec3(-1.6,2.6,-.2);q.xz=rot(.28)*q.xz;float cc=0.;if(a<.1)cc=max(smoothstep(.55,.35,abs(abs(q.x)-4.35)),smoothstep(.50,.30,abs(q.x+.15)));else if(a>.9){q=p-vec3(5.1,2.5,1.3);q.xz=rot(.10)*q.xz;cc=smoothstep(.5,.3,abs(abs(q.x)-1.35));}
    float w=fbm(p*3.);M.c=mix(vec3(.80,.68,.52),vec3(.72,.58,.42),w);M.c=mix(M.c,vec3(.94,.925,.88),cc);M.ro=.6;M.f0=.03;M.ss=.14;`,
  bump: `return .05*ns(p*9.)+.03*ns(p*18.);`,
};
DISHES.appam = {
  target: [0, .5, 0], bound: [9.2, 3.6, 9], step: .55,
  lib: `float AR(float a){return 8.4+.16*sin(a*5.)+.14*sin(a*11.+1.)+.22*ns2(vec2(a*14.,3.));}
    float aH(vec2 q){float r=length(q);return .25+1.75*smoothstep(3.6,8.6,r)+1.15*exp(-pow(r/3.1,4.))+.06*sin(q.x*1.2)*sin(q.y)+.12*sin(atan(q.y,q.x)*6.)*smoothstep(6.,8.4,r);}`,
  scene: `float r=length(p.xz),a=atan(p.z,p.x);float d=max(abs(p.y-aH(p.xz))-.05-.35*exp(-pow(r/3.3,4.)),r-AR(a));float lace=smoothstep(6.4,8.2,r);if(lace>0.&&d<.3){vec3 v=vor(vec3(p.xz*2.4,2.));d=max(d,(.10+.13*lace)-v.x-.25*(1.-lace)-step(v.z,.45));}U(d*.8,F(0));`,
  mat: `float r=length(p.xz);float v=vor(vec3(p.xz*2.4,2.)).x,v2=vor(vec3(p.xz*4.5,5.)).x,w=fbm(p*1.1);float br=smoothstep(4.6,8.5,r)*(.75+.6*(w-.5))+.14*smoothstep(3.4,5.,r)*smoothstep(.45,.15,v);
    vec3 c=mix(vec3(.92,.885,.79),vec3(.82,.58,.27),smoothstep(.12,.50,br));c=mix(c,vec3(.44,.165,.035),smoothstep(.52,.98,br));M.c=c;M.ro=mix(.42,.34,br);M.f0=.04;M.ss=.25*(1.-smoothstep(4.,7.,r))+.03;M.tl=.12*smoothstep(5.,7.,r);`,
  bump: `float r=length(p.xz);return -.07*smoothstep(.34,.08,vor(vec3(p.xz*2.9,1.)).x)-.035*smoothstep(.36,.1,vor(vec3(p.xz*6.5,3.)).x)+.015*fbm(p*7.);`,
};
DISHES.paniyaram = {
  target: [0, 1.2, 0], bound: [7.4, 5.4, 6.6], step: .68,
  lib: `float pn(vec3 q,float s){float t=q.y>0.?1.72:1.95;float d=ell(q,vec3(2.05,t,2.05));d=smin(d,ell(q-vec3(0,.55,0),vec3(2.12,.55,2.12)),.4);return d+.12*(fbm(q*1.0+s*5.)-.5)-.03*smoothstep(.4,.1,vor(q*2.2+s).x);}`,
  scene: [[-3.6, 1.8, 1.1, 0, .1], [.7, 1.8, 2.3, .15, .3], [-1.4, 1.8, -2.3, 0, .5], [3.6, 1.85, -1.3, .3, .7], [.0, 3.75, -.15, -.25, .9]].map(([x, y, z, t, s]) => `{vec3 q=p-${v3([x, y, z])};q.xy=rot(${f(t)})*q.xy;q.yz=rot(${f(t * .8)})*q.yz;U(pn(q,${f(s)}),F(0),${f(s)});}`).join('')
    + obj('box(q,vec3(.3,.04,.12),.03)', [-.2, 5.35, .1], [.5, 0, .1], 'COCO') + obj('ell(q,vec3(.13,.10,.13))', [.5, 5.25, .5], 0, 'SEED'),
  mat: `float w=fbm(p*1.0+a*9.),w2=fbm(p*3.);float br=1.35*(w-.40)+.35*(w2-.5)+.25;M.c=mix(vec3(.80,.50,.16),vec3(.58,.245,.045),smoothstep(.1,.45,br));M.c=mix(M.c,vec3(.24,.070,.014),smoothstep(.45,.85,br));M.ro=.26;M.f0=.05;M.ss=.12;`,
  bump: `return -.035*smoothstep(.36,.1,vor(p*3.6).x)+.03*fbm(p*5.);`,
};
DISHES.kali = {
  target: [0, 1.6, 0], bound: [6, 5.4, 6], step: .75,
  lib: `float G(vec2 q){return 0.;}`,
  scene: `float d=ell(p-vec3(0,1.75,0),vec3(4.6,3.0,4.5))+.22*(fbm(p*.65)-.5)+.03*fbm(p*3.);d=smax(d,-(ell(p-vec3(-.1,4.95,.35),vec3(1.7,1.05,1.6))),.5);U(d*.85,F(0));U(max(ell(p-vec3(-.1,4.95,.35),vec3(1.75,1.10,1.65)),p.y-4.32),F(1));`,
  mat: `if(m<.5){float w=fbm(p*1.4);M.c=mix(vec3(.135,.055,.030),vec3(.21,.095,.055),w);M.c=mix(M.c,vec3(.30,.16,.10),step(.86,vor(p*4.).z)*.4);M.ro=.24;M.f0=.045;M.ss=.08;}else{M.c=vec3(.74,.42,.045);M.ro=.03;M.f0=.05;M.ss=.35;}`,
  bump: `if(m<.5)return .05*fbm(p*2.4)+.02*ns(p*9.);return .004*ns(p*2.);`,
};
DISHES.bread = {
  target: [0, .9, 0], bound: [8.6, 3.6, 7.2], step: .7,
  lib: `float sl(vec3 q){vec2 u=q.xz;float d=length(max(abs(u-vec2(0,.5))-vec2(3.5,3.3),0.))-.55;d=min(d,length(vec2(max(abs(u.x)-2.9,0.),(u.y+3.2)*1.15))-1.45);d=smin(d,length(vec2(max(abs(u.x)-2.6,0.),u.y+3.1))-1.5,.4);return smax(d,abs(q.y)-.62,.22)+.03*(fbm(q*1.5)-.5);}`,
  scene: `{vec3 q=p-vec3(2.0,.66,.1);q.xz=rot(-.35)*q.xz;U(sl(q),F(0),.1);}{vec3 q=p-vec3(-2.0,1.70,.3);q.xy=rot(.20)*q.xy;q.xz=rot(.22)*q.xz;U(sl(q),F(0),.9);}`,
  mat: `vec3 q;if(a<.5){q=p-vec3(2.0,.66,.1);q.xz=rot(-.35)*q.xz;}else{q=p-vec3(-2.0,1.70,.3);q.xy=rot(.20)*q.xy;q.xz=rot(.22)*q.xz;}vec3 k=q;k.y=0.;float in_=sl(k);float w=fbm(p*2.);
    float cr=smoothstep(-.34,-.12,in_);M.c=mix(mix(vec3(.90,.80,.60),vec3(.84,.70,.46),w),mix(vec3(.50,.215,.055),vec3(.36,.13,.03),w),cr);M.ro=mix(.7,.38,cr);M.f0=.035;M.ss=.18*(1.-cr)+.03;`,
  bump: `return -.09*smoothstep(.40,.10,vor(p*3.4).x)-.05*smoothstep(.4,.1,vor(p*7.).x)+.02*fbm(p*9.);`,
};
DISHES.sandwich = {
  target: [0, 1.4, 0], bound: [8, 5.6, 6.4], step: .6,
  lib: `float tri(vec2 u,float s){return max(-u.y-1.7*s,max(dot(u,normalize(vec2(1,1))),dot(u,normalize(vec2(-1,1))))-1.55*s);} 
   float lay(vec3 q,float y,float t,float s,float rr){return smax(tri(q.xz,s)-rr,abs(q.y-y)-t,.18);}
   void sw(vec3 q,float a){float w=.10*sin(q.x*2.3)+.08*sin(q.x*5.+q.z*3.);U(lay(q,.55,.48,1.85,.15),F(0),a);U(lay(q,3.05,.48,1.85,.15),F(0),a);
     U(lay(q,1.18+w,.07,1.95,.30+.12*sin(q.x*7.))*.7,F(3),a);U(lay(q,1.5,.16,1.80,.15),F(1),a);U(lay(q,1.86+.03*sin(q.x*2.),.12,1.88,.20)*.9,F(2),a);U(lay(q,2.16,.14,1.78,.15),F(4),a);U(lay(q,2.45-w*.7,.06,1.95,.32+.10*sin(q.x*6.))*.7,F(3),a);}`,
  scene: `{vec3 q=p-vec3(-2.7,.05,-1.0);q.xz=rot(2.75)*q.xz;sw(q,.1);}{vec3 q=p-vec3(3.1,.05,.8);q.xz=rot(3.55)*q.xz;sw(q,.9);}`,
  mat: `float w=fbm(p*2.);if(m<.5){vec3 q=a<.5?p-vec3(-2.7,.05,-1.0):p-vec3(3.1,.05,.8);float t=smoothstep(.55,.9,n.y);float br=.55*fbm(p*1.3)+.45*fbm(p*4.);M.c=mix(vec3(.88,.76,.54),mix(vec3(.76,.47,.17),vec3(.42,.165,.04),smoothstep(.35,.7,br)),t);M.ro=.55;M.ss=.12;}
    else if(m<1.5){M.c=vec3(.70,.07,.02);M.ro=.12;M.ss=.15;}else if(m<2.5){M.c=vec3(.90,.54,.075);M.ro=.28;M.ss=.2;}else if(m<3.5){M.c=mix(vec3(.13,.29,.025),vec3(.30,.46,.08),w);M.ro=.3;M.tl=.25;}else{M.c=vec3(.66,.74,.40);M.ro=.16;M.ss=.2;}M.f0=.04;`,
  bump: `if(m<.5)return -.06*smoothstep(.4,.1,vor(p*4.).x)+.04*fbm(p*7.);return .02*fbm(p*3.);`,
};
