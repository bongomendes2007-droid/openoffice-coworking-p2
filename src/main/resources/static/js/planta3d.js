// Planta 3D do coworking, gerada a partir das salas cadastradas no sistema.
// Girar: arrastar · Zoom: rolagem/pinça · Clique numa sala: a câmera voa até ela e abre o painel.
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { CSS2DRenderer, CSS2DObject } from 'three/addons/renderers/CSS2DRenderer.js';

const palco = document.getElementById('cena');
const dados = JSON.parse(document.getElementById('dados-espacos').textContent || '[]');
const dataEscolhida = palco.dataset.data;
const reduzMovimento = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

function semSuporte(msg) {
    palco.innerHTML = '<div class="sem-3d">' + msg + '</div>';
}

let renderer;
try {
    renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
} catch (e) {
    semSuporte('Seu navegador não conseguiu abrir a planta 3D. As salas estão listadas logo abaixo.');
    throw e;
}

// ---------- Cena, câmera e luz ----------
const cena = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(38, 1, 0.1, 600);
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.05;
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
palco.appendChild(renderer.domElement);

const rotulos = new CSS2DRenderer();
rotulos.domElement.style.position = 'absolute';
rotulos.domElement.style.inset = '0';
rotulos.domElement.style.pointerEvents = 'none';
palco.appendChild(rotulos.domElement);

cena.add(new THREE.HemisphereLight(0xdff3ea, 0x0e1513, 1.1));
const sol = new THREE.DirectionalLight(0xffe9c7, 2.4);
sol.castShadow = true;
sol.shadow.mapSize.set(2048, 2048);
sol.shadow.bias = -0.0004;
cena.add(sol);
const preenchimento = new THREE.DirectionalLight(0x9fd6ff, 0.5);
preenchimento.position.set(-20, 14, -10);
cena.add(preenchimento);

// ---------- Cores da marca (vêm das variáveis CSS do tema) ----------
const estilo = getComputedStyle(document.documentElement);
const corCss = (nome, padrao) => {
    const v = estilo.getPropertyValue(nome).trim();
    return /^#[0-9a-fA-F]{6}$/.test(v) ? new THREE.Color(v).getHex() : padrao;
};

// ---------- Materiais ----------
const mat = {
    laje: new THREE.MeshStandardMaterial({ color: corCss('--p-laje', 0x1c2824), roughness: 0.95 }),
    corredor: new THREE.MeshStandardMaterial({ color: corCss('--p-corredor', 0x2b3a35), roughness: 0.9 }),
    parede: new THREE.MeshStandardMaterial({ color: 0xe7ebe8, roughness: 0.85 }),
    vidro: new THREE.MeshStandardMaterial({ color: 0x9fd6c8, roughness: 0.1, metalness: 0.1, transparent: true, opacity: 0.22 }),
    madeira: new THREE.MeshStandardMaterial({ color: 0xb9895c, roughness: 0.6 }),
    escuro: new THREE.MeshStandardMaterial({ color: 0x2a3431, roughness: 0.7 }),
    cadeira: new THREE.MeshStandardMaterial({ color: 0x334a44, roughness: 0.75 }),
    tela: new THREE.MeshStandardMaterial({ color: 0x0d1412, roughness: 0.3, emissive: 0x153a33, emissiveIntensity: 0.6 }),
    planta: new THREE.MeshStandardMaterial({ color: 0x3f8f5a, roughness: 0.8 }),
    vaso: new THREE.MeshStandardMaterial({ color: 0xd9d2c5, roughness: 0.7 }),
    sofa: new THREE.MeshStandardMaterial({ color: 0x6f7f9a, roughness: 0.9 }),
};
const CORES_PISO = { livre: 0x2a7a63, ocupado: 0x4a5552, vip: 0x5a4a82, escolhido: corCss('--p-acento', 0xe8b04a) };

function caixa(w, h, d, material, x, y, z, grupo) {
    const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material);
    m.position.set(x, y, z);
    m.castShadow = true;
    m.receiveShadow = true;
    grupo.add(m);
    return m;
}

function cadeira(x, z, giro, grupo) {
    const g = new THREE.Group();
    caixa(0.46, 0.08, 0.46, mat.cadeira, 0, 0.46, 0, g);
    caixa(0.46, 0.5, 0.07, mat.cadeira, 0, 0.74, -0.2, g);
    caixa(0.06, 0.44, 0.06, mat.escuro, 0, 0.22, 0, g);
    g.position.set(x, 0, z);
    g.rotation.y = giro;
    grupo.add(g);
}

function vasoPlanta(x, z, grupo) {
    const v = new THREE.Mesh(new THREE.CylinderGeometry(0.2, 0.16, 0.4, 16), mat.vaso);
    v.position.set(x, 0.2, z);
    v.castShadow = true;
    grupo.add(v);
    const p = new THREE.Mesh(new THREE.SphereGeometry(0.36, 16, 12), mat.planta);
    p.position.set(x, 0.72, z);
    p.castShadow = true;
    grupo.add(p);
}

// ---------- Tamanho de cada espaço ----------
function tamanho(e) {
    switch (e.tipo) {
        case 'SALA_REUNIAO': return { w: 4.4 + Math.min(e.capacidade, 14) * 0.22, d: 4.6 };
        case 'SALA_PRIVADA': return { w: 3.8, d: 3.8 };
        case 'AUDITORIO': return { w: 8.5, d: 7.2 };
        default: return { w: 2.3, d: 2.3 };
    }
}

// ---------- Mobília por tipo ----------
function mobiliar(e, t, grupo) {
    if (e.tipo === 'SALA_REUNIAO') {
        const mw = t.w * 0.58, md = 1.4;
        caixa(mw, 0.07, md, mat.madeira, 0, 0.76, 0, grupo);
        caixa(mw * 0.5, 0.7, 0.3, mat.escuro, 0, 0.38, 0, grupo);
        const n = Math.min(e.capacidade, 14);
        const porLado = Math.ceil(n / 2);
        for (let i = 0; i < n; i++) {
            const lado = i % 2 === 0 ? 1 : -1;
            const k = Math.floor(i / 2);
            const x = -mw / 2 + (mw / porLado) * (k + 0.5);
            cadeira(x, lado * (md / 2 + 0.42), lado > 0 ? Math.PI : 0, grupo);
        }
        caixa(1.6, 0.9, 0.06, mat.tela, 0, 1.45, -t.d / 2 + 0.2, grupo);
        vasoPlanta(t.w / 2 - 0.5, -t.d / 2 + 0.5, grupo);
    } else if (e.tipo === 'SALA_PRIVADA') {
        caixa(1.5, 0.06, 0.75, mat.madeira, -0.5, 0.75, -0.9, grupo);
        caixa(0.7, 0.4, 0.04, mat.tela, -0.5, 1.0, -1.15, grupo);
        cadeira(-0.5, -0.25, Math.PI, grupo);
        caixa(1.6, 0.42, 0.75, mat.sofa, 0.6, 0.21, 1.1, grupo);
        caixa(1.6, 0.45, 0.18, mat.sofa, 0.6, 0.55, 1.42, grupo);
        vasoPlanta(1.4, -1.3, grupo);
    } else if (e.tipo === 'AUDITORIO') {
        caixa(t.w * 0.7, 0.3, 1.6, mat.escuro, 0, 0.15, -t.d / 2 + 1.0, grupo);
        caixa(3.2, 1.6, 0.06, mat.tela, 0, 1.9, -t.d / 2 + 0.25, grupo);
        for (let fila = 0; fila < 4; fila++) {
            for (let c = 0; c < 7; c++) {
                cadeira(-2.7 + c * 0.9, -0.4 + fila * 1.05, Math.PI, grupo);
            }
        }
    } else {
        caixa(1.4, 0.06, 0.72, mat.madeira, 0, 0.75, -0.35, grupo);
        caixa(0.06, 0.72, 0.6, mat.escuro, -0.62, 0.37, -0.35, grupo);
        caixa(0.06, 0.72, 0.6, mat.escuro, 0.62, 0.37, -0.35, grupo);
        caixa(0.58, 0.34, 0.04, mat.tela, 0, 1.02, -0.6, grupo);
        cadeira(0, 0.35, Math.PI, grupo);
    }
}

// ---------- Paredes em corte (maquete) ----------
function paredes(t, portaNaFrente, vidroNaFrente, grupo) {
    const h = 1.15, esp = 0.12;
    caixa(t.w, h, esp, mat.parede, 0, h / 2, -t.d / 2, grupo);
    caixa(esp, h, t.d, mat.parede, -t.w / 2, h / 2, 0, grupo);
    caixa(esp, h, t.d, mat.parede, t.w / 2, h / 2, 0, grupo);
    const porta = 1.2;
    const resto = (t.w - porta) / 2;
    const frente = portaNaFrente ? t.d / 2 : -t.d / 2;
    const material = vidroNaFrente ? mat.vidro : mat.parede;
    const alt = vidroNaFrente ? 2.2 : h;
    caixa(resto, alt, esp, material, -t.w / 2 + resto / 2, alt / 2, frente, grupo);
    caixa(resto, alt, esp, material, t.w / 2 - resto / 2, alt / 2, frente, grupo);
}

// ---------- Monta o andar ----------
const salas = dados.filter(e => e.tipo !== 'ESTACAO');
const estacoes = dados.filter(e => e.tipo === 'ESTACAO');
const CORREDOR = 3.2, VAO = 0.5;
const fileiras = [[], []];
const larguras = [0, 0];
salas.sort((a, b) => tamanho(b).w * tamanho(b).d - tamanho(a).w * tamanho(a).d)
    .forEach(e => { const i = larguras[0] <= larguras[1] ? 0 : 1; fileiras[i].push(e); larguras[i] += tamanho(e).w + VAO; });

const posicoes = new Map();
fileiras.forEach((fila, i) => {
    let x = 0;
    fila.forEach(e => {
        const t = tamanho(e);
        const z = i === 0 ? -(CORREDOR / 2 + t.d / 2) : (CORREDOR / 2 + t.d / 2);
        posicoes.set(e.id, { x: x + t.w / 2, z, t, frente: i === 0 });
        x += t.w + VAO;
    });
});
let larguraSalas = Math.max(larguras[0], larguras[1], 6);
const colunas = 2, celula = 2.6;
const linhasEst = Math.ceil(estacoes.length / colunas);
estacoes.forEach((e, k) => {
    const c = k % colunas, l = Math.floor(k / colunas);
    const x = larguraSalas + 1.2 + c * celula + celula / 2;
    const z = (l - (linhasEst - 1) / 2) * celula;
    posicoes.set(e.id, { x, z, t: tamanho(e), frente: true, aberta: true });
});
const larguraTotal = larguraSalas + (estacoes.length ? 1.2 + colunas * celula : 0);
const profundidades = salas.map(e => tamanho(e).d);
const profTotal = Math.max(CORREDOR + 2 * Math.max(0, ...profundidades), linhasEst * celula + 1, 8);
const desloc = new THREE.Vector3(-larguraTotal / 2, 0, 0);

const andar = new THREE.Group();
cena.add(andar);
caixa(larguraTotal + 3, 0.3, profTotal + 3, mat.laje, larguraTotal / 2, -0.15, 0, andar).castShadow = false;
caixa(larguraSalas, 0.02, CORREDOR, mat.corredor, larguraSalas / 2, 0.01, 0, andar).castShadow = false;
if (estacoes.length) {
    caixa(colunas * celula + 0.6, 0.02, linhasEst * celula + 0.6, mat.corredor, larguraSalas + 1.2 + colunas * celula / 2, 0.01, 0, andar).castShadow = false;
}
andar.position.copy(desloc);

const espacos = new Map(); // id -> { dados, grupo, piso, rotulo, centro }
const clicaveis = [];

function corDoPiso(e) {
    if (e.vip) return CORES_PISO.vip;
    return e.ocupadoAgora ? CORES_PISO.ocupado : CORES_PISO.livre;
}

dados.forEach((e, ordem) => {
    const p = posicoes.get(e.id);
    if (!p) return;
    const g = new THREE.Group();
    g.position.set(p.x, 0, p.z);
    const pisoMat = new THREE.MeshStandardMaterial({ color: corDoPiso(e), roughness: 0.7, emissive: 0x000000 });
    const piso = caixa(p.t.w - 0.12, 0.06, p.t.d - 0.12, pisoMat, 0, 0.04, 0, g);
    piso.castShadow = false;
    if (!p.aberta) {
        paredes(p.t, p.frente, e.tipo === 'SALA_REUNIAO' || e.tipo === 'AUDITORIO', g);
    }
    const mob = new THREE.Group();
    mobiliar(e, p.t, mob);
    if (!p.frente && !p.aberta) mob.rotation.y = Math.PI;
    g.add(mob);
    g.traverse(o => { o.userData.espacoId = e.id; if (o.isMesh) clicaveis.push(o); });

    const div = document.createElement('div');
    div.className = 'rotulo-sala' + (e.ocupadoAgora ? ' ocupado' : '') + (e.vip ? ' vip' : '');
    div.innerHTML = '<span class="ponto"></span>';
    div.appendChild(document.createTextNode(e.nome));
    div.style.pointerEvents = 'auto';
    div.addEventListener('click', ev => { ev.stopPropagation(); selecionar(e.id); });
    const rotulo = new CSS2DObject(div);
    rotulo.position.set(0, p.aberta ? 1.6 : 2.6, 0);
    g.add(rotulo);

    andar.add(g);
    const centro = new THREE.Vector3(p.x, 0, p.z).add(desloc);
    espacos.set(e.id, { dados: e, grupo: g, piso, div, centro, tamanho: p.t });

    if (!reduzMovimento) {
        g.position.y = -2.5;
        g.userData.atraso = 120 + ordem * 70;
    }
});

// ---------- Câmera e controles ----------
const vao = Math.max(larguraTotal, profTotal);
// Em telas largas a maquete fica à direita, deixando o título à esquerda legível.
const telaLarga = window.innerWidth > 880;
const alvoGeral = new THREE.Vector3(telaLarga ? -vao * 0.24 : 0, 0, telaLarga ? 0 : vao * 0.08);
const visaoGeral = { pos: alvoGeral.clone().add(new THREE.Vector3(vao * 0.55, vao * 0.72, vao * 0.95)), alvo: alvoGeral };
camera.position.copy(visaoGeral.pos);
sol.position.set(vao * 0.4, vao * 1.1, vao * 0.3);
sol.shadow.camera.left = -vao; sol.shadow.camera.right = vao;
sol.shadow.camera.top = vao; sol.shadow.camera.bottom = -vao;
sol.shadow.camera.far = vao * 4;

const controles = new OrbitControls(camera, renderer.domElement);
controles.enableDamping = true;
controles.dampingFactor = 0.08;
controles.maxPolarAngle = 1.32;
controles.minDistance = 4;
controles.maxDistance = vao * 2.4;
controles.autoRotate = !reduzMovimento;
controles.autoRotateSpeed = 0.55;
controles.target.copy(visaoGeral.alvo);
controles.addEventListener('start', () => { controles.autoRotate = false; });

function ajustarTamanho() {
    const w = palco.clientWidth, h = palco.clientHeight;
    renderer.setSize(w, h);
    rotulos.setSize(w, h);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
}
new ResizeObserver(ajustarTamanho).observe(palco);
ajustarTamanho();

// ---------- Animação de câmera ----------
let voo = null;
function voar(pos, alvo, ms = 1000) {
    if (reduzMovimento) {
        camera.position.copy(pos); controles.target.copy(alvo); return;
    }
    voo = { de: camera.position.clone(), deAlvo: controles.target.clone(), para: pos, paraAlvo: alvo, inicio: performance.now(), ms };
}
const suave = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;

// ---------- Seleção e painel ----------
const painel = document.getElementById('painel-sala');
let selecionado = null;

function pintar(id, escolhido) {
    const s = espacos.get(id);
    if (!s) return;
    s.piso.material.color.setHex(escolhido ? CORES_PISO.escolhido : corDoPiso(s.dados));
    s.piso.material.emissive.setHex(escolhido ? 0x3a2a08 : 0x000000);
    s.div.classList.toggle('ativo', escolhido);
}

function el(tag, classe, texto) {
    const n = document.createElement(tag);
    if (classe) n.className = classe;
    if (texto !== undefined) n.textContent = texto;
    return n;
}

function mostrarMidia(container, m) {
    container.innerHTML = '';
    if (!m) {
        const v = el('div', 'vazio-midia', 'As fotos e os vídeos desta sala aparecem aqui assim que forem enviados pelo painel do espaço.');
        container.appendChild(v);
        return;
    }
    if (m.video) {
        const v = document.createElement('video');
        v.src = m.url; v.controls = true; v.playsInline = true; v.muted = true; v.autoplay = !reduzMovimento; v.loop = true;
        container.appendChild(v);
    } else {
        const i = document.createElement('img');
        i.src = m.url; i.alt = 'Foto da sala';
        container.appendChild(i);
    }
}

function preencherPainel(e) {
    painel.querySelector('[data-campo=nome]').textContent = e.nome;
    painel.querySelector('[data-campo=tipo]').textContent = e.tipoDescricao;
    painel.querySelector('[data-campo=descricao]').textContent = e.descricao || '';
    const fatos = painel.querySelector('[data-campo=fatos]');
    fatos.innerHTML = '';
    fatos.appendChild(el('span', 'fato destaque', e.preco));
    fatos.appendChild(el('span', 'fato', 'até ' + e.capacidade + (e.capacidade === 1 ? ' pessoa' : ' pessoas')));
    fatos.appendChild(el('span', 'fato', e.regra));
    const midia = painel.querySelector('[data-campo=midia]');
    const minis = painel.querySelector('[data-campo=miniaturas]');
    minis.innerHTML = '';
    mostrarMidia(midia, e.midias[0]);
    if (e.midias.length > 1) {
        e.midias.forEach((m, i) => {
            const b = document.createElement('button');
            b.type = 'button';
            b.setAttribute('aria-label', (m.video ? 'Vídeo ' : 'Foto ') + (i + 1));
            if (i === 0) b.classList.add('ativo');
            if (m.video) {
                const v = document.createElement('video'); v.src = m.url; v.muted = true; v.preload = 'metadata';
                b.appendChild(v); b.appendChild(el('span', 'play', '▶'));
            } else {
                const im = document.createElement('img'); im.src = m.url; im.alt = '';
                b.appendChild(im);
            }
            b.addEventListener('click', () => {
                minis.querySelectorAll('button').forEach(x => x.classList.remove('ativo'));
                b.classList.add('ativo');
                mostrarMidia(midia, m);
            });
            minis.appendChild(b);
        });
    }
    const horas = painel.querySelector('[data-campo=horas]');
    horas.innerHTML = '';
    if (!e.livres.length) {
        horas.appendChild(el('span', 'suave', 'Sem horário livre neste dia. Experimente outra data.'));
    } else {
        e.livres.slice(0, 14).forEach(h => {
            const a = el('a', '', h + 'h');
            a.href = '/reservar/sala/' + encodeURIComponent(e.id) + '?data=' + dataEscolhida + '&hora=' + h;
            horas.appendChild(a);
        });
    }
    const ir = painel.querySelector('[data-campo=link]');
    ir.href = '/reservar/sala/' + encodeURIComponent(e.id) + '?data=' + dataEscolhida;
}

function selecionar(id) {
    const s = espacos.get(id);
    if (!s) return;
    if (selecionado) pintar(selecionado, false);
    selecionado = id;
    pintar(id, true);
    controles.autoRotate = false;
    preencherPainel(s.dados);
    painel.classList.add('aberto');
    const tam = Math.max(s.tamanho.w, s.tamanho.d);
    const dist = Math.max(5.5, tam * 1.55);
    const largo = window.innerWidth > 880;
    const alvo = s.centro.clone().add(new THREE.Vector3(largo ? tam * 0.28 : 0, 0.6, largo ? 0 : tam * 0.3));
    const dir = new THREE.Vector3(0.55, 0.85, 1).normalize();
    voar(alvo.clone().add(dir.multiplyScalar(dist)), alvo);
}

function fecharPainel() {
    if (selecionado) pintar(selecionado, false);
    selecionado = null;
    painel.classList.remove('aberto');
    voar(visaoGeral.pos.clone(), visaoGeral.alvo.clone());
}
painel.querySelector('[data-acao=fechar]').addEventListener('click', fecharPainel);
document.addEventListener('keydown', ev => { if (ev.key === 'Escape' && selecionado) fecharPainel(); });

// Cartões da lista abaixo: "Ver na planta 3D"
document.querySelectorAll('[data-ver-3d]').forEach(b => b.addEventListener('click', ev => {
    ev.preventDefault();
    palco.scrollIntoView({ behavior: reduzMovimento ? 'auto' : 'smooth' });
    setTimeout(() => selecionar(b.dataset.ver3d), reduzMovimento ? 0 : 450);
}));

// ---------- Clique e passar o mouse ----------
const raio = new THREE.Raycaster();
const ponteiro = new THREE.Vector2();
let inicioToque = null;

function espacoSob(ev) {
    const r = renderer.domElement.getBoundingClientRect();
    ponteiro.x = ((ev.clientX - r.left) / r.width) * 2 - 1;
    ponteiro.y = -((ev.clientY - r.top) / r.height) * 2 + 1;
    raio.setFromCamera(ponteiro, camera);
    const hit = raio.intersectObjects(clicaveis, false)[0];
    return hit ? hit.object.userData.espacoId : null;
}
renderer.domElement.addEventListener('pointerdown', ev => { inicioToque = { x: ev.clientX, y: ev.clientY }; });
renderer.domElement.addEventListener('pointerup', ev => {
    if (!inicioToque) return;
    const moveu = Math.hypot(ev.clientX - inicioToque.x, ev.clientY - inicioToque.y);
    inicioToque = null;
    if (moveu > 6) return;
    const id = espacoSob(ev);
    if (id) selecionar(id);
});
let ultimoHover = null;
renderer.domElement.addEventListener('pointermove', ev => {
    if (ev.buttons) return;
    const id = espacoSob(ev);
    renderer.domElement.style.cursor = id ? 'pointer' : 'grab';
    if (id !== ultimoHover) {
        if (ultimoHover && espacos.get(ultimoHover)) espacos.get(ultimoHover).div.classList.remove('ativo');
        if (id && espacos.get(id)) espacos.get(id).div.classList.add('ativo');
        if (selecionado && espacos.get(selecionado)) espacos.get(selecionado).div.classList.add('ativo');
        ultimoHover = id;
    }
});

// ---------- Laço de animação ----------
const inicioCena = performance.now();
function quadro(agora) {
    espacos.forEach(s => {
        const atraso = s.grupo.userData.atraso;
        if (atraso !== undefined) {
            const t = Math.min(1, Math.max(0, (agora - inicioCena - atraso) / 700));
            s.grupo.position.y = -2.5 * (1 - suave(t));
            if (t >= 1) delete s.grupo.userData.atraso;
        }
    });
    if (voo) {
        const t = Math.min(1, (agora - voo.inicio) / voo.ms);
        const k = suave(t);
        camera.position.lerpVectors(voo.de, voo.para, k);
        controles.target.lerpVectors(voo.deAlvo, voo.paraAlvo, k);
        if (t >= 1) voo = null;
    }
    controles.update();
    renderer.render(cena, camera);
    rotulos.render(cena, camera);
    requestAnimationFrame(quadro);
}
requestAnimationFrame(quadro);

// Abre direto uma sala quando o link traz #sala-ID
const ancora = location.hash.replace('#sala-', '');
if (ancora && espacos.has(ancora)) setTimeout(() => selecionar(ancora), 900);
