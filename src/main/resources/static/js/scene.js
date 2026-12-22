// 書頁鯨魚和漂浮的書（T24）。只負責畫面，拿掉這個檔案網站照樣能用：
// 沒有 WebGL、或使用者設定「減少動態效果」時不會啟動，頁面改顯示 CSS 漸層和一般圖片。
import * as THREE from 'three';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

const PAGE_COUNT = 9000;
const DISTANCE = 15;
const FOV = 40;
const HALF_HEIGHT = Math.tan(THREE.MathUtils.degToRad(FOV / 2)) * DISTANCE;

const damp = (from, to, speed, dt) => from + (to - from) * (1 - Math.exp(-speed * dt));
const smooth = THREE.MathUtils.smoothstep;
const random = Math.random;

// ===== 鯨魚：每一張書頁的位置和朝向 =====
function whalePage(i) {
    const part = i / PAGE_COUNT;
    if (part < .76) { // 身體，s 是從頭到尾的比例
        const s = Math.pow(random(), .85), a = random() * Math.PI * 2;
        const radius = s < .1 ? Math.sqrt(s / .1) * 1.25
            : s < .32 ? 1.25 + .4 * Math.sin((s - .1) / .22 * 1.57)
                : .16 + 1.49 * Math.pow(1 - (s - .32) / .68, 1.45);
        return [[5.4 - s * 11.4, Math.sin(a) * radius * .88, Math.cos(a) * radius],
            [s < .1 ? 1.4 * (1 - s * 10) : .1, Math.sin(a), Math.cos(a)]];
    }
    const side = i % 2 ? 1 : -1, u = random();
    if (part < .89) { // 胸鰭
        const w = (random() - .5) * 1.15 * (1 - u * .75);
        return [[2.3 - u * 1.9 + w, -.75 - u * 1.5, side * (1.1 + u * 3.1)], [.1, 1, side * .45]];
    }
    const w = random() * 1.35 * (1 - u) + .05; // 尾鰭
    return [[-5.9 - u * 1.15 + w * .75, .02, side * u * 2.4], [0, 1, 0]];
}

const VERTEX = `
attribute vec3 whale, whaleNormal, drift; attribute vec4 r;
uniform float t, burst, camY, leave; uniform vec3 mouse, offset; uniform float size, turn;
varying vec2 vUv; varying vec3 vN, vW; varying float vTone;
mat3 rot(vec3 a,float x){float s=sin(x),c=cos(x),o=1.-c;return mat3(o*a.x*a.x+c,o*a.x*a.y+a.z*s,o*a.z*a.x-a.y*s,o*a.x*a.y-a.z*s,o*a.y*a.y+c,o*a.y*a.z+a.x*s,o*a.z*a.x+a.y*s,o*a.y*a.z-a.x*s,o*a.z*a.z+c);}
vec3 swim(vec3 p){
  float tail=smoothstep(3.,-7.,p.x); p.y+=sin(p.x*.42+t*1.5)*.95*tail*tail+sin(t*.75)*.25;
  float fin=smoothstep(1.2,4.,abs(p.z))*step(-1.,p.x); p.y+=sin(t*1.5+1.)*fin*.9;
  float a=turn+t*.13,c=cos(a),s=sin(a);
  return vec3(c*p.x-s*p.z,p.y,s*p.x+c*p.z)*size+offset;
}
void main(){
  vUv=uv; float delay=r.x*.5, f=smoothstep(delay,delay+.5,burst), arc=sin(f*3.1416);
  vec3 a=swim(whale);
  vec3 b=drift; b.y=camY-10.+mod(drift.y-t*(.25+r.y*.35)-camY,20.); b.x+=sin(t*.4+r.x*30.)*.7;
  vec3 P=mix(a,b,f); float spin=r.y*6.28+t*.7+f*7.;
  P+=vec3(cos(spin)*3.6,sin(spin*1.3+r.z*6.)*2.4,sin(spin)*3.4)*arc*(.35+r.z);
  vec3 n=normalize(whaleNormal+(r.xyz-.5)*(.75+f*3.));
  vec3 d=P-mouse; float push=exp(-dot(d.xy,d.xy)*.8)*(1.-burst);
  P+=normalize(vec3(d.xy+.001,1.2*(r.z-.2)))*push*1.45;
  float w=arc*9.*(r.w-.5)+push*5.*(r.y-.3)+sin(t*2.+r.x*40.)*.16+f*t*(r.w-.5)*1.4;
  vec3 T=normalize(cross(abs(n.y)>.95?vec3(1,0,0):vec3(0,1,0),n)); mat3 M=rot(normalize(r.yzw-.5),w)*mat3(T,cross(n,T),n);
  vec3 q=position; q.z+=sin(q.x*9.+t*3.+r.x*9.)*.02+q.x*q.x*2.5;
  float stay=step(r.z,.05); q*=(.75+r.w*.6)*size*mix(1.,stay*1.25,smoothstep(.45,1.,f))*(1.-leave);
  vW=P+M*q; vN=M*vec3(-position.x*3.,0.,1.); vTone=r.w; gl_Position=projectionMatrix*viewMatrix*vec4(vW,1.);
}`;

const FRAGMENT = `
uniform float day; uniform vec3 shade, fill, key, glow, mid; varying vec2 vUv; varying vec3 vN, vW; varying float vTone;
void main(){
  vec3 n=normalize(vN),V=normalize(cameraPosition-vW); if(dot(n,V)<0.)n=-n;
  float d=max(dot(n,normalize(vec3(.6,.55,.55))),0.),back=max(dot(-n,normalize(vec3(.6,.55,.55))),0.);
  vec3 paper=mix(vec3(.97,.94,.88),vec3(.86,.85,.84),vTone);
  float row=floor(vUv.y*9.),line=step(.55,fract(vUv.y*9.))*step(.12,vUv.x)*step(vUv.x,.32+.56*fract(sin(row*9.+vTone*70.)*43.))*step(.08,vUv.y)*step(vUv.y,.92);
  paper*=1.-line*.35*step(.35,vTone);
  vec3 dusk=paper*(mix(shade,fill,clamp(n.y*.5+.5,0.,1.))+key*1.25*d+glow*back*.45);
  dusk+=glow*pow(1.-max(dot(n,V),0.),3.)*max(dot(n,normalize(vec3(.8,-.3,-.7)))+.4,0.)*.5;
  dusk=mix(dusk,mid*.9,smoothstep(14.,30.,length(cameraPosition-vW))*.7);
  vec3 light=dusk*.4; // 散開後退到背景，前面的文字才看得清楚
  gl_FragColor=vec4(pow(mix(dusk,light,day),vec3(.4)),1.);
}`;

const SKY = `
uniform float t, day, stars, leave; uniform vec3 base, top, mid, low, glow, dawn; varying vec2 vUv;
float h(vec2 p){return fract(sin(dot(p,vec2(12.9,78.2)))*43758.5);}
void main(){float y=vUv.y;
  vec3 c=mix(low,mid,smoothstep(0.,.55,y)); c=mix(c,top,smoothstep(.4,1.,y));
  vec2 cell=floor(vUv*vec2(260.,150.)); float s=h(cell); vec3 star=vec3(stars)*(1.-leave)*step(.9965,s)*smoothstep(.5,.0,length(fract(vUv*vec2(260.,150.))-.5))*(.6+.4*sin(t*2.+s*900.))*mix(smoothstep(.15,.6,y),.8,day);
  c+=glow*.2*exp(-8.*length((vUv-vec2(.72,.16))*vec2(1.6,1.)));
  // 天亮：由下往上變成頁面底色
  float up=smoothstep(0.,1.,clamp(day*2.-y,0.,1.)); c=mix(c,dawn,up*(1.-up)*1.6); c=mix(c,base,up)+star;
  c+=(h(vUv*900.+t)-.5)*.018*(1.-up); gl_FragColor=vec4(c,1.);}`;

// ===== 游標黑洞：書頁散開後，游標周圍的背景像經過重力透鏡一樣彎曲 =====
// 書頁和天空先畫到一張貼圖，再用這個 shader 貼到畫面。偏折量是 E²/r，離游標越近彎得越多。
const LENS = `
uniform sampler2D view; uniform vec2 hole; uniform float power, aspect, t; uniform vec3 glow; varying vec2 vUv;
float h(vec2 p){return fract(sin(dot(p,vec2(12.9,78.2)))*43758.5);}
float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}
void main(){
  if(power<.01){gl_FragColor=texture2D(view,vUv);return;}
  vec2 d=(vUv-hole)*vec2(aspect,1.); float r=max(length(d),.0001),E=.125*power,R=.042*power;
  float bent=r-E*E/r*smoothstep(.75,.15,r);
  vec3 c=texture2D(view,hole+d/r*bent/vec2(aspect,1.)).rgb;
  c*=smoothstep(R,R*1.25,r);
  // 吸積盤：後半圈被折到黑洞上下方，前半圈橫過黑洞前面；轉向我們的那一側比較亮
  float a=.22; vec2 p=mat2(cos(a),-sin(a),sin(a),cos(a))*d; float side=1.+.55*clamp(p.x/(R*2.),-1.,1.);
  float halo=exp(-pow((r-R*1.32)/(R*.13),2.))+.35*smoothstep(R*1.1,R*1.35,r)*exp(-(r-R*1.35)/(R*.45));
  float q=length(p*vec2(1.,9.)),ang=atan(p.y*9.,p.x);
  float disc=smoothstep(R*1.2,R*1.6,q)*smoothstep(R*3.4,R*1.7,q)*(p.y<0.||r>R*1.2?1.:0.)*(.55+.6*n(vec2(q/R*5.,ang*2.-t*1.6)));
  c+=glow*side*(halo*.75+disc*.95)*power;
  gl_FragColor=vec4(c,1.);
}`;

// ===== 立體的書：封面用賣家上傳的照片，書背顏色取照片的平均色 =====
function averageColor(image) {
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 1;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    context.drawImage(image, 0, 0, 1, 1);
    const [r, g, b] = context.getImageData(0, 0, 1, 1).data;
    return new THREE.Color(`rgb(${r}, ${g}, ${b})`);
}

function createBook(texture) {
    const height = 2.1, depth = .3;
    const width = height * THREE.MathUtils.clamp(texture.image.width / texture.image.height, .55, 1.35);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = 8;
    const cloth = new THREE.MeshPhysicalMaterial({ color: averageColor(texture.image), roughness: .45, clearcoat: .6 });
    const front = new THREE.MeshPhysicalMaterial({ map: texture, roughness: .6, clearcoat: .25, clearcoatRoughness: .45 });
    const paper = new THREE.MeshStandardMaterial({ color: '#f4ecdc', roughness: .95, side: THREE.DoubleSide });
    const group = new THREE.Group();
    const add = (geometry, material, x, z, parent = group) => {
        const mesh = new THREE.Mesh(geometry, material);
        mesh.position.set(x, 0, z);
        parent.add(mesh);
    };
    add(new THREE.BoxGeometry(width, height, .03), cloth, 0, -depth / 2);
    add(new THREE.BoxGeometry(.03, height, depth + .03), cloth, -width / 2, 0);
    add(new THREE.BoxGeometry(width - .07, height - .08, depth - .03), paper, -.01, 0);
    const hinge = new THREE.Group();
    hinge.position.set(-width / 2, 0, depth / 2);
    add(new THREE.BoxGeometry(width, height, .03), [cloth, cloth, cloth, cloth, front, cloth], width / 2, 0, hinge);
    group.add(hinge);
    const leaves = [0, 1, 2, 3, 4].map(k => {
        const leaf = new THREE.Group();
        leaf.position.set(-width / 2 + .02, 0, depth / 2 - .02 - k * .012);
        add(new THREE.PlaneGeometry(width - .08, height - .1), paper, (width - .08) / 2, 0, leaf);
        group.add(leaf);
        return leaf;
    });
    group.userData.open = amount => {
        hinge.rotation.y = -amount * 2.5;
        leaves.forEach((leaf, k) => leaf.rotation.y = -amount * (2.2 - k * .42));
    };
    return group;
}

// options.login：登入和註冊頁，只有鯨魚，不隨捲動變化
export function startScene(canvas, options = {}) {
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return null;
    let renderer;
    try {
        renderer = new THREE.WebGLRenderer({ canvas, antialias: true });
    } catch (e) {
        return null;
    }
    document.documentElement.classList.add('has-scene');
    renderer.setPixelRatio(Math.min(devicePixelRatio, 1.75));
    renderer.autoClear = false;
    const scene = new THREE.Scene(), front = new THREE.Scene(); // front 是書，不受黑洞影響
    const camera = new THREE.PerspectiveCamera(FOV, 1, .1, 200);
    front.environment = new THREE.PMREMGenerator(renderer).fromScene(new RoomEnvironment(), .04).texture;
    front.environmentIntensity = .55;
    const sun = new THREE.DirectionalLight('#fff4e6', 1.6);
    front.add(sun, sun.target);

    const uniforms = {
        t: { value: 0 }, burst: { value: 0 }, day: { value: 0 }, camY: { value: 0 }, leave: { value: 0 },
        mouse: { value: new THREE.Vector3(99, 99, 0) }, offset: { value: new THREE.Vector3() },
        size: { value: 1 }, turn: { value: -.62 }, stars: { value: 0 }
    };
    // 顏色都從 css/site.css 的變數讀，shader 直接用 sRGB 數值，不做線性轉換
    const colors = { base: '--sky-pale', top: '--scene-top', mid: '--scene-mid', low: '--scene-low', glow: '--scene-glow',
        dawn: '--scene-dawn', shade: '--scene-shade', fill: '--scene-fill', key: '--scene-key' };
    function readColors() {
        const style = getComputedStyle(document.documentElement);
        Object.entries(colors).forEach(([name, variable]) => {
            const value = parseInt(style.getPropertyValue(variable).trim().slice(1), 16);
            uniforms[name] = uniforms[name] || { value: new THREE.Vector3() };
            uniforms[name].value.set(value >> 16, value >> 8 & 255, value & 255).divideScalar(255);
        });
        uniforms.stars.value = Number(style.getPropertyValue('--scene-stars'));
    }
    readColors();
    const sky = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({
        depthTest: false, depthWrite: false, uniforms, fragmentShader: SKY,
        vertexShader: 'varying vec2 vUv;void main(){vUv=uv;gl_Position=vec4(position.xy,1.,1.);}'
    }));
    sky.frustumCulled = false;
    sky.renderOrder = -1;
    scene.add(sky);

    const page = new THREE.PlaneGeometry(.21, .29, 3, 3);
    const geometry = new THREE.InstancedBufferGeometry();
    geometry.index = page.index;
    geometry.setAttribute('position', page.attributes.position);
    geometry.setAttribute('uv', page.attributes.uv);
    geometry.instanceCount = PAGE_COUNT;
    const data = { whale: [], whaleNormal: [], drift: [], r: [] };
    for (let i = 0; i < PAGE_COUNT; i++) {
        const [position, normal] = whalePage(i);
        data.whale.push(...position);
        data.whaleNormal.push(...normal);
        data.drift.push((random() - .5) * 32, random() * 20, -8.5 + random() * 7.5);
        data.r.push(random(), random(), random(), random());
    }
    Object.entries(data).forEach(([name, values]) => geometry.setAttribute(name,
        new THREE.InstancedBufferAttribute(new Float32Array(values), name === 'r' ? 4 : 3)));
    const pages = new THREE.Mesh(geometry, new THREE.ShaderMaterial({
        side: THREE.DoubleSide, uniforms, vertexShader: VERTEX, fragmentShader: FRAGMENT
    }));
    pages.frustumCulled = false;
    scene.add(pages);

    const target = new THREE.WebGLRenderTarget(1, 1, { samples: 4, wrapS: THREE.MirroredRepeatWrapping, wrapT: THREE.MirroredRepeatWrapping });
    const lens = { view: { value: target.texture }, hole: { value: new THREE.Vector2(.5, .5) }, power: { value: 0 }, aspect: { value: 1 },
        t: uniforms.t, glow: uniforms.glow };
    const lensQuad = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({
        depthTest: false, depthWrite: false, uniforms: lens, fragmentShader: LENS,
        vertexShader: 'varying vec2 vUv;void main(){vUv=uv;gl_Position=vec4(position.xy,0.,1.);}'
    }));
    lensQuad.frustumCulled = false;

    const pointer = new THREE.Vector2(9, 9), eased = new THREE.Vector2(), look = new THREE.Vector2();
    let overText = false, holeSize = 0;
    addEventListener('pointermove', e => {
        pointer.set(e.clientX / innerWidth * 2 - 1, 1 - e.clientY / innerHeight * 2);
        overText = Boolean(e.target.closest?.('.popular-card > div, .popular > h2, .popular > p, .site-nav a')); // 黑洞縮小，不擋文字
    });

    function resize() {
        const width = canvas.clientWidth, height = canvas.clientHeight;
        renderer.setSize(width, height, false);
        target.setSize(renderer.domElement.width, renderer.domElement.height);
        lens.aspect.value = width / height;
        camera.aspect = width / height;
        camera.updateProjectionMatrix();
        const wide = Math.min(1, camera.aspect / 1.65);
        uniforms.size.value = (options.login ? .84 : .92) * wide;
        uniforms.offset.value.set(options.login ? -3.5 * wide : 1.7 * wide, options.login ? .3 : 1.75, 0);
    }
    addEventListener('resize', resize);
    resize();

    // 書跟著頁面上的 .book-stage 走：每一格算出它在畫面上的位置，換成 3D 座標
    const books = [];
    const loader = new THREE.TextureLoader();
    function setBooks(stages) {
        books.splice(0).forEach(book => front.remove(book.group));
        stages.forEach((stage, index) => loader.load(stage.querySelector('img').src, texture => {
            const book = { stage, index, group: createBook(texture), hover: 0, active: false };
            stage.addEventListener('pointerenter', () => book.active = true);
            stage.addEventListener('pointerleave', () => book.active = false);
            stage.addEventListener('focus', () => book.active = true);
            stage.addEventListener('blur', () => book.active = false);
            stage.classList.add('is-3d');
            front.add(book.group);
            books.push(book);
        }));
    }

    let scroll = scrollY, last = performance.now(), time = 0;
    renderer.setAnimationLoop(now => {
        const dt = Math.min((now - last) / 1000, .05);
        last = now;
        const end = options.login ? Infinity : options.end();
        canvas.style.visibility = scrollY > end + innerHeight ? 'hidden' : '';
        if (canvas.style.visibility) return;
        time += dt;
        const velocity = THREE.MathUtils.clamp((scrollY - scroll) / innerHeight, -1, 1);
        scroll = damp(scroll, scrollY, 9, dt);
        if (pointer.x < 9) look.lerp(pointer, 1 - Math.exp(-4 * dt));
        eased.lerp(pointer.x < 9 ? pointer : look, 1 - Math.exp(-10 * dt));
        const viewport = scroll / innerHeight;
        uniforms.t.value = time;
        uniforms.burst.value = options.login ? 0 : smooth(viewport, .05, .95);
        uniforms.day.value = options.login ? 0 : smooth(viewport, .25, .95);
        uniforms.leave.value = options.login ? 0 : smooth(scroll, end - innerHeight * .9, end - innerHeight * .1);
        // 相機位置和頁面同步往下，才有一路往下潛的感覺
        const y = options.login ? 0 : -scrollY / innerHeight * HALF_HEIGHT * 2;
        uniforms.camY.value = y;
        camera.position.set(look.x * .7, y + look.y * .4, DISTANCE);
        camera.lookAt(look.x * .1, y, 0);
        camera.rotation.z = velocity * .05;
        sun.position.set(6 + look.x * 5, y + 7 + look.y * 3, 9);
        sun.target.position.set(0, y, 0);
        uniforms.mouse.value.set(pointer.x < 9 ? eased.x * HALF_HEIGHT * camera.aspect : 99, y + eased.y * HALF_HEIGHT, 0);
        books.forEach(({ stage, group, index }, i) => {
            const book = books[i], rect = stage.getBoundingClientRect();
            group.visible = rect.bottom > -200 && rect.top < innerHeight + 200;
            if (!group.visible) return;
            book.hover = damp(book.hover, book.active ? 1 : 0, 6, dt);
            const x = ((rect.left + rect.width / 2) / innerWidth * 2 - 1), top = 1 - (rect.top + rect.height / 2) / innerHeight * 2;
            const side = x < 0 ? 1 : -1;
            group.position.set(x * HALF_HEIGHT * camera.aspect, y + top * HALF_HEIGHT + Math.sin(time * .8 + index * 2) * .14, book.hover * .7);
            group.scale.setScalar(rect.height / innerHeight * HALF_HEIGHT * 2 / 2.1 * .82);
            group.rotation.set(Math.sin(time * .5 + index) * .07 - top * .35 - look.y * .22 * book.hover,
                side * (.42 + top * .5) * (1 - book.hover) + look.x * .45 + .2 * book.hover,
                Math.sin(time * .45 + index * 1.3) * .05 + velocity * .5);
            group.userData.open(.07 + .05 * Math.sin(time * 1.8 + index) + book.hover * .3 + Math.min(.25, Math.abs(velocity) * .8));
        });
        lens.hole.value.set(eased.x * .5 + .5, eased.y * .5 + .5);
        holeSize = damp(holeSize, pointer.x > 8 ? 0 : overText ? .3 : 1, 7, dt);
        lens.power.value = holeSize * smooth(uniforms.burst.value, .35, .9) * (1 - uniforms.leave.value);
        renderer.setRenderTarget(target);
        renderer.clear();
        renderer.render(scene, camera);
        renderer.setRenderTarget(null);
        renderer.clear();
        renderer.render(lensQuad, camera);
        renderer.clearDepth();
        renderer.render(front, camera);
    });
    return { setBooks };
}
