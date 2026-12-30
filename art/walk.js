// The walkers of the steps page: painted clay dolls as they stand on the steps of a Tamil kolu, and what lies along their road.
// Local axes of a doll: x is where it walks to, y is up, z its side. One doll for each body shape, for everybody: tunic, trousers, a yellow cloth bag.
const BUILDS = {
  slim: { ch: [1.20, 1.72], be: [1.10, 1.45], hi: [1.30, 1.68], th: .66, sk: .50, ar: .44, c: [.80, .40, .025] },
  middle: { ch: [1.48, 2.00], be: [1.42, 1.82], hi: [1.58, 1.98], th: .86, sk: .62, ar: .55, c: [.035, .23, .07] },
  strong: { ch: [1.92, 2.72], be: [1.58, 2.10], hi: [1.68, 2.12], th: 1.08, sk: .80, ar: .82, c: [.035, .16, .36] },
  soft: { ch: [1.76, 2.22], be: [2.05, 2.38], hi: [2.12, 2.62], th: 1.14, sk: .78, ar: .76, c: [.52, .055, .035] },
  round: { ch: [2.18, 2.66], be: [2.85, 3.05], hi: [2.66, 3.15], th: 1.40, sk: .92, ar: .95, c: [.27, .055, .20] },
};
const FRAMES = 8;
function doll(b, o) {
  const wide = b.ch[1] * .84, V = a => v3(a), S = Math.sin, C = Math.cos;
  // Each joint from the phase of the step; a still doll stands with its feet together.
  const leg = (ph, z) => { const go = o.go ? 1 : 0, a = go * .50 * S(ph), k = go * (.10 + .85 * Math.max(0, S(ph + 1.9)) ** 1.5); const h = [0, 6.6, z], n = [h[0] + 3.05 * S(a), h[1] - 3.05 * C(a), z], g = a - k, t = [n[0] + 3.05 * S(g), n[1] - 3.05 * C(g), z]; return { h, n, t, g }; };
  const z = b.hi[1] * .46, L = leg(o.ph || 0, z), R = leg((o.ph || 0) + Math.PI, -z), low = Math.min(L.t[1], R.t[1]) - .42, up = -low;
  const arm = (ph, s) => { const a = (o.go ? .55 : .05) * S(ph), sh = [0, 11.75, s * wide], out = s * (.35 + b.ar * .3), e = [sh[0] + 2.35 * S(a), sh[1] - 2.35 * C(a), sh[2] + out], w = [e[0] + 2.2 * S(a + (o.go ? .55 : .18)), e[1] - 2.2 * C(a + (o.go ? .55 : .18)), e[2] + s * .08]; return { sh, e, w }; };
  const A = arm((o.ph || 0) + Math.PI, 1), B = arm(o.ph || 0, -1);
  const foot = l => `{vec3 q=p-${V([l.t[0], l.t[1], l.t[2]])};q.xy=rot(${f(-(o.go ? Math.max(-.7, Math.min(.5, l.g * .9)) : 0))})*q.xy;U(ell(q-vec3(.42,-.12,0.),vec3(1.12,.42,.55)),F(1));U(box(q-vec3(.45,-.40,0.),vec3(1.22,.12,.60),.1),F(4));}`;
  const limb = (l, m1, m2, r1, r2) => `U(cone(p,${V(l[0])},${V(l[1])},${f(r1)},${f(r1 * .86)}),${m1});U(cone(p,${V(l[1])},${V(l[2])},${f(r1 * .84)},${f(r2)}),${m2});`;
  const hem = o.go ? .55 * Math.abs(S(o.ph || 0)) : 0;
  return {
    w: o.px || 320, h: o.px || 320, half: 9.3, target: [0, 8.45, 0], bound: [9, 17.6, 7], tile: 160, spp: o.spp || 300, step: .62, bounces: 4, el: 9, expo: .62, floor: 'vec3(.20,.10,.05)',
    lib: `vec3 W(vec3 p){p.xz=rot(${f(o.yaw)})*p.xz;p.y-=${f(up)};return p;}
    float cone(vec3 p,vec3 a,vec3 b,float r1,float r2){vec3 q=p-a,d=b-a;float t=clamp(dot(q,d)/dot(d,d),0.,1.);return length(q-d*t)-mix(r1,r2,t);}
    vec2 prof(float y){vec2 h=vec2(${f(b.hi[0] * 1.16 + hem)},${f(b.hi[1] * 1.12)}),a=vec2(${b.hi.map(f)}),e=vec2(${b.be.map(f)}),c=vec2(${b.ch.map(f)}),n=vec2(.62,.80);
      vec2 r=mix(h,a,smoothstep(3.9,7.2,y));r=mix(r,e,smoothstep(7.0,9.1,y));r=mix(r,c,smoothstep(9.0,11.2,y));return mix(r,n,smoothstep(11.3,13.1,y));}
    float tunic(vec3 p){vec2 r=prof(p.y);float k=min(r.x,r.y),w=length(p.xz/r);float fold=.05*sin(atan(p.z,p.x)*9.+1.)*smoothstep(7.,4.,p.y);float d=(w-1.)*k+fold;
      d=smax(d,p.y-13.0,.5);d=smax(d,3.95-p.y,.18);${[A, B].map(a => `d=smin(d,cone(p,${V(a.sh)},${V(a.e)},${f(b.ar + .12)},${f(b.ar + .02)}),.55);`).join('')}return d;}
    vec3 HD(vec3 p){return p-vec3(.18,15.0,0.);}
    float hair(vec3 q){float d=ell(q-vec3(-.28,.32,0.),vec3(1.62,1.60,1.56));d=max(d,-(q.x-.35+.55*q.y*-1.*.35-.25*abs(q.z)*0.)*1.*step(0.,1.)*-1.);return max(d,-(-(q.x*.86-q.y*.62)+.42));}`,
    scene: `p=W(p);U(tunic(p),F(0));U(cyl(p-vec3(.05,13.2,0.),.60,.75,.1),F(1));{vec3 q=HD(p);U(smin(ell(q,vec3(1.36,1.62,1.32)),ell(q-vec3(1.30,-.12,0.),vec3(.26,.24,.20)),.22),F(1));U(ell(vec3(q.x+.05,q.y+.10,abs(q.z)-1.30),vec3(.24,.34,.16)),F(1));U(hair(q),F(2));}
      ${limb([L.h, L.n, L.t], 'F(3)', 'F(3)', b.th, b.sk)}${limb([R.h, R.n, R.t], 'F(3)', 'F(3)', b.th, b.sk)}${foot(L)}${foot(R)}
      ${[A, B].map(a => `U(cone(p,${V(a.e)},${V(a.w)},${f(b.ar * .88)},${f(b.ar * .70)}),F(1));` + `U(ell(p-${V([a.w[0] + .1, a.w[1] - .25, a.w[2]])},vec3(.46,.55,.36)),F(1));`).join('')}
      ${o.bag === false ? '' : `{vec3 q=p-${V([A.w[0], A.w[1] - 2.35, A.w[2] + .12])};q.xy=rot(${f(o.go ? .16 * S((o.ph || 0) + Math.PI) : 0)})*q.xy;float bl=.05*sin(q.x*3.)*smoothstep(1.,-1.,q.y);U(box(q,vec3(1.15,1.20,.34+.10*smoothstep(.8,-.8,q.y)),.22)+bl,F(5));U(max(abs(length((q-vec3(0.,1.15,0.)).xy*vec2(1.25,.95))-.72)-.07,abs(q.z)-.10),F(5));}`}`,
    mat: `vec3 l=W(p);float an=atan(l.z,l.x);
      if(m<.5){vec3 c=${V(b.c)};c*=.90+.2*fbm(l*1.3);vec3 g=vec3(.86,.52,.07);
        if(m<.5){float h=l.y-3.95;c=mix(c,g,smoothstep(.62,.56,h)*smoothstep(.18,.24,h));vec2 u=vec2(fract(an*14./3.14159265)-.5,(h-1.05)*2.6);c=mix(c,vec3(.88,.80,.62),smoothstep(.27,.22,length(u)));
          float nk=l.y-12.35;c=mix(c,g,smoothstep(.22,.16,abs(nk))*smoothstep(1.55,1.45,abs(l.z)));float pl=abs(l.z)-.16;c=mix(c,g,step(0.,l.x)*smoothstep(.05,0.,abs(pl))*smoothstep(9.6,9.7,l.y)*smoothstep(12.4,12.3,l.y));}
        M.c=c;M.ro=.34;M.f0=.045;M.ss=.05;}
      else if(m<1.5){vec3 q=HD(l);vec3 c=mix(vec3(.40,.185,.085),vec3(.46,.22,.105),fbm(l*1.1));
        if(l.y>13.3){float s=sign(q.z);vec2 e=vec2(abs(q.z)-.50,q.y-.14);float in1=step(.55,q.x);float w=length(e*vec2(1.,1.75));c=mix(c,vec3(.86,.82,.74),in1*smoothstep(.27,.24,w));c=mix(c,vec3(.012,.008,.006),in1*smoothstep(.15,.125,length(e-vec2(-.01,-.01))));
          float br=abs(q.y-.50-.10*cos((abs(q.z)-.5)*4.));c=mix(c,vec3(.02,.012,.008),in1*smoothstep(.075,.045,br)*smoothstep(.36,.30,abs(e.x)));
          float mo=abs(q.y+.72-.55*q.z*q.z);c=mix(c,vec3(.36,.045,.03),in1*smoothstep(.085,.05,mo)*smoothstep(.46,.40,abs(q.z)));c=mix(c,vec3(.55,.16,.08),.35*in1*smoothstep(.34,.10,length(vec2(abs(q.z)-.80,q.y+.42))));}
        M.c=c;M.ro=.33;M.f0=.045;M.ss=.10;}
      else if(m<2.5){M.c=vec3(.020,.013,.010);M.ro=.28;M.f0=.05;}
      else if(m<3.5){M.c=vec3(.80,.74,.60)*(.93+.12*fbm(l*1.5));M.ro=.42;M.f0=.04;M.ss=.06;}
      else if(m<4.5){M.c=vec3(.16,.06,.022);M.ro=.4;M.f0=.04;}
      else{M.c=vec3(.90,.56,.05)*(.9+.15*ns(l*vec3(16.,16.,3.)));M.ro=.55;M.f0=.035;}`,
    bump: `if(m>1.5&&m<2.5)return .03*ns(p*vec3(5.,2.,5.));return .008*fbm(p*3.);`,
  };
}
Object.keys(BUILDS).forEach(k => { DISHES['stand_' + k] = doll(BUILDS[k], { yaw: 1.05, px: 384, spp: 360 }); for (let i = 0; i < FRAMES; i++) DISHES[`walk_${k}_${i}`] = doll(BUILDS[k], { yaw: .42, go: true, ph: i / FRAMES * 2 * Math.PI, bag: true }); });

// ---------- along the road ----------
const road = (o) => Object.assign({ half: 9.3, tile: 160, spp: 300, step: .7, bounces: 4, el: 9, expo: .62, floor: 'vec3(.20,.10,.05)' }, o);
const CONE = `float cone(vec3 p,vec3 a,vec3 b,float r1,float r2){vec3 q=p-a,d=b-a;float t=clamp(dot(q,d)/dot(d,d),0.,1.);return length(q-d*t)-mix(r1,r2,t);}`;
// A kilometre stone as on Indian roads: white, with a yellow head. The app writes the number on it.
DISHES.road_stone = road({ w: 288, h: 288, half: 4.6, target: [0, 3.7, 0], bound: [4, 7.6, 3],
  scene: `p.xz=rot(.10)*p.xz;float d=max(length(vec2(p.x,max(p.y-4.2,0.)))-2.45,abs(p.z)-.62);vec2 k=vec2(length(vec2(p.x,max(p.y-4.2,0.)))-2.45+.22,abs(p.z)-.62+.22);d=length(max(k,0.))+min(max(k.x,k.y),0.)-.22;U(d,F(0));U(box(p-vec3(0.,.25,0.),vec3(3.1,.42,1.25),.16),F(1));`,
  mat: `if(m<.5){vec3 c=vec3(.84,.81,.73)*(.86+.18*fbm(p*1.1));c=mix(c,vec3(.88,.52,.03),smoothstep(4.62,4.68,p.y));c=mix(c,vec3(.32,.17,.09),.55*smoothstep(1.6,.4,p.y+.7*fbm(p*1.6)));M.c=c;M.ro=.55;}else{M.c=vec3(.45,.40,.34)*(.7+.4*fbm(p*1.5));M.ro=.7;}`, bump: `return .03*fbm(p*4.);` });
// A palmyra, the tree of Tamil Nadu.
const fan = (i, n) => { const a = i / n * 2 * Math.PI + .3 * Math.sin(i * 7), e = .95 * Math.sin(i * 2.399 + .5) + .25, L = 2.5 + .5 * Math.sin(i * 5); return `{vec3 q=p-vec3(${f(.0)},15.3,0.);q.xz=rot(${f(a)})*q.xz;q.xy=rot(${f(e)})*q.xy;U(cone(q,vec3(0.),vec3(${f(L)},0.,0.),.09,.05),F(1),.2);q.x-=${f(L)};float an=atan(q.z,q.x),r=length(q.xz);float edge=1.75*(.80+.20*abs(sin(an*11.)))*smoothstep(2.3,1.7,abs(an));float dd=max(r-edge,abs(q.y+.05*r*r-.10*abs(fract(an*3.5)-.5)*r)-.035);U(dd*.55,F(1),${f((i * .37) % 1)});}`; };
DISHES.road_palm = road({ w: 384, h: 384, half: 10.6, target: [0, 9.6, 0], bound: [5.6, 21, 5.6], step: .6, lib: CONE,
  scene: `{float x=.35*sin(p.y*.16);vec3 q=p-vec3(x,0.,0.);float r=.62-.018*q.y+.35*exp(-q.y*1.2)+.045*abs(sin(q.y*2.6));U(max(length(q.xz)-r,q.y-15.4)*.8,F(0));}` + [...Array(17)].map((_, i) => fan(i, 17)).join('') + [0, 1, 2, 3].map(i => `U(ell(p-vec3(${f(.75 * Math.cos(i * 1.7))},${f(14.5 - .25 * (i % 2))},${f(.75 * Math.sin(i * 1.7))}),vec3(.44)),F(2));`).join(''),
  mat: `if(m<.5){M.c=mix(vec3(.10,.065,.045),vec3(.20,.14,.10),fbm(vec3(p.x*2.,p.y*3.,p.z*2.)));M.ro=.75;}else if(m<1.5){M.c=mix(vec3(.045,.15,.025),vec3(.13,.27,.045),a);M.ro=.38;M.tl=.25;}else{M.c=vec3(.07,.022,.03);M.ro=.3;}` });
// The goal: two banana plants tied to the posts and a string of mango leaves between them, as at the door of a feast.
const blade = (x, y, a, L, k) => `{vec3 q=p-vec3(${f(x)},${f(y)},${f(.12 * k)});q.xz=rot(${f(.35 * k)})*q.xz;q.xy=rot(${f(a)})*q.xy;q.x-=${f(L)};float t=clamp(q.x/${f(L)},-1.,1.);q.y+=.30*${f(L)}*(t+1.)*(t+1.)*.5;float w=1.05*pow(max(1.-t*t,0.),.45);float dd=max(max(abs(q.x)-${f(L)},abs(q.z)-w),abs(q.y-.22*abs(q.z))-.05);U(dd*.5,F(1),${f((k * .37 + 1) % 1)});}`;
const plant = (x, s) => `U(cone(p,vec3(${f(x)},0.,0.),vec3(${f(x + s * .15)},10.6,0.),.72,.40),F(0));` + [[1.15, 2.7], [.75, 3.0], [2.0, 2.9], [2.45, 2.6], [1.55, 2.3]].map(([a, L], i) => blade(x + s * .15, 10.2, a, L, i - 2)).join('') + `U(ell(p-vec3(${f(x - s * .9)},8.0,.7),vec3(.34,.75,.34)),F(4));`;
DISHES.road_gate = road({ w: 480, h: 384, half: 11.4, target: [0, 7.9, 0], bound: [11.4, 16.6, 5], step: .55, lib: CONE,
  scene: plant(-6.2, -1) + plant(6.2, 1) + `{float s=p.x/6.;if(abs(p.x)<6.3){float y=9.3-.95*(1.-s*s);U((length(vec2(p.y-y,p.z-.35))-.07)*.8,F(2));float c=(floor(p.x/.86)+.5)*.86;float i=mod(floor(p.x/.86),3.);vec3 q=p-vec3(c,9.3-.95*(1.-c*c/36.)-.72,.35);if(i<1.5)U(ell(q,vec3(.27,.78,.08))*.8,F(3),i*.4);else U(ell(q-vec3(0.,.42,0.),vec3(.32,.32,.32))*.9,F(5));}}`,
  mat: `if(m<.5){M.c=mix(vec3(.13,.24,.05),vec3(.30,.30,.10),fbm(vec3(p.x*3.,p.y*.5,p.z*3.)));M.ro=.4;}else if(m<1.5){M.c=mix(vec3(.05,.19,.02),vec3(.13,.32,.04),a);M.ro=.33;M.tl=.3;}else if(m<2.5){M.c=vec3(.42,.30,.16);}else if(m<3.5){M.c=mix(vec3(.05,.20,.03),vec3(.12,.27,.04),a);M.ro=.3;}else if(m<4.5){M.c=vec3(.26,.03,.07);M.ro=.35;}else{M.c=vec3(.92,.42,.02);M.ro=.6;M.ss=.1;}`, bump: `if(m>4.5)return .10*ns(p*7.);return 0.;` });
