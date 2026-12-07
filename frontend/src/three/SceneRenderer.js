import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { CSS2DObject, CSS2DRenderer } from 'three/addons/renderers/CSS2DRenderer.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';

const DEFAULT_SETTINGS = {
  spacing: 1.15,
  depth: 1,
  labels: true,
  flow: true,
  grid: true,
  autoRotate: true,
};

const MATERIAL_PRESETS = {
  metal: { metalness: 0.62, roughness: 0.36, envMapIntensity: 1.0 },
  painted: { metalness: 0.22, roughness: 0.6, envMapIntensity: 0.58 },
  glass: { metalness: 0.08, roughness: 0.08, envMapIntensity: 1.3 },
  rubber: { metalness: 0.02, roughness: 0.92, envMapIntensity: 0.35 },
  emissive: { metalness: 0.14, roughness: 0.38, envMapIntensity: 0.65 },
};

function clamp(value, min, max) {
  return Math.max(min, Math.min(max, value));
}

function disposeMaterial(material) {
  if (!material) return;
  ['map', 'alphaMap', 'emissiveMap', 'normalMap', 'roughnessMap'].forEach((key) => {
    if (material[key]?.dispose) material[key].dispose();
  });
  material.dispose();
}

function createParticleTexture() {
  const canvas = document.createElement('canvas');
  canvas.width = 64;
  canvas.height = 64;
  const ctx = canvas.getContext('2d');
  const gradient = ctx.createRadialGradient(32, 32, 0, 32, 32, 32);
  gradient.addColorStop(0, 'rgba(255,255,255,1)');
  gradient.addColorStop(0.22, 'rgba(190,255,246,0.95)');
  gradient.addColorStop(0.55, 'rgba(79,214,194,0.45)');
  gradient.addColorStop(1, 'rgba(79,214,194,0)');
  ctx.fillStyle = gradient;
  ctx.fillRect(0, 0, 64, 64);
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  return texture;
}

export class SceneRenderer {
  constructor(container, callbacks = {}) {
    this.container = container;
    this.callbacks = callbacks;
    this.settings = { ...DEFAULT_SETTINGS };
    this.sceneData = null;
    this.hiddenLayers = new Set();
    this.selectedLayerId = null;
    this.layerGroups = new Map();
    this.allMeshes = [];
    this.elevationItems = [];
    this.depthMeshes = [];
    this.spinGroups = [];
    this.statusMaterials = [];
    this.labelObjects = [];
    this.flowSources = [];
    this.flowParticles = [];
    this.flowPoints = null;
    this.selectionHelper = null;
    this.cameraTween = null;
    this._raf = null;
    this._startedAt = performance.now();
    this._lastFrameAt = this._startedAt;
    this._fpsWindowStart = this._startedAt;
    this._fpsFrames = 0;
    this._pointerDown = null;
    this._hoverTimer = null;
    this._labelProjection = new THREE.Vector3();

    this._init();
  }

  _init() {
    const width = Math.max(1, this.container.clientWidth);
    const height = Math.max(1, this.container.clientHeight);

    this.renderer = new THREE.WebGLRenderer({
      antialias: true,
      alpha: true,
      preserveDrawingBuffer: true,
      powerPreference: 'high-performance',
    });
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.setSize(width, height, false);
    this.renderer.setClearColor(0x000000, 0);
    this.renderer.outputColorSpace = THREE.SRGBColorSpace;
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 0.84;
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = THREE.PCFShadowMap;
    this.renderer.domElement.className = 'three-canvas-el';
    this.container.appendChild(this.renderer.domElement);

    this.labelRenderer = new CSS2DRenderer();
    this.labelRenderer.setSize(width, height);
    this.labelRenderer.domElement.className = 'three-label-layer';
    this.container.appendChild(this.labelRenderer.domElement);

    this.scene = new THREE.Scene();
    this.scene.fog = new THREE.FogExp2(0x071019, 0.008);

    this.camera = new THREE.PerspectiveCamera(38, width / height, 0.1, 400);
    this.camera.position.set(30, 26, 34);

    this.controls = new OrbitControls(this.camera, this.renderer.domElement);
    this.controls.enableDamping = true;
    this.controls.dampingFactor = 0.065;
    this.controls.rotateSpeed = 0.72;
    this.controls.zoomSpeed = 0.9;
    this.controls.panSpeed = 0.7;
    this.controls.minDistance = 6;
    this.controls.maxDistance = 130;
    this.controls.maxPolarAngle = Math.PI * 0.495;
    this.controls.target.set(0, 2, 0);
    this.controls.autoRotate = true;
    this.controls.autoRotateSpeed = 0.5;

    this._setupEnvironment();
    this._setupGround();
    this._setupLights();

    this.contentGroup = new THREE.Group();
    this.contentGroup.name = 'svg-scene';
    this.scene.add(this.contentGroup);

    this._bindEvents();
    this._resize();
    this._animate();
  }

  _setupEnvironment() {
    const pmrem = new THREE.PMREMGenerator(this.renderer);
    const room = new RoomEnvironment();
    this.environmentTexture = pmrem.fromScene(room, 0.04).texture;
    this.scene.environment = this.environmentTexture;
    this.scene.environmentIntensity = 0.44;
    room.dispose?.();
    pmrem.dispose();
  }

  _setupGround() {
    const floor = new THREE.Mesh(
      new THREE.CircleGeometry(46, 96),
      new THREE.MeshStandardMaterial({
        color: 0x071019,
        roughness: 0.93,
        metalness: 0.16,
        transparent: true,
        opacity: 0.94,
      })
    );
    floor.rotation.x = -Math.PI / 2;
    floor.position.y = -0.055;
    floor.receiveShadow = true;
    this.scene.add(floor);
    this.floor = floor;

    this.grid = new THREE.GridHelper(64, 64, 0x315866, 0x172f3a);
    this.grid.position.y = 0.006;
    this.grid.material.transparent = true;
    this.grid.material.opacity = 0.36;
    this.grid.material.depthWrite = false;
    this.scene.add(this.grid);

    const rings = new THREE.Group();
    [18, 24, 30, 36].forEach((radius, index) => {
      const ring = new THREE.Mesh(
        new THREE.RingGeometry(radius, radius + 0.035, 160),
        new THREE.MeshBasicMaterial({
          color: index === 0 ? 0x4fd6c2 : 0x2c5564,
          transparent: true,
          opacity: index === 0 ? 0.22 : 0.15,
          side: THREE.DoubleSide,
          depthWrite: false,
        })
      );
      ring.rotation.x = -Math.PI / 2;
      ring.position.y = 0.008;
      rings.add(ring);
    });
    this.scene.add(rings);
    this.rings = rings;
  }

  _setupLights() {
    const hemi = new THREE.HemisphereLight(0xc6e8ff, 0x101b24, 0.52);
    this.scene.add(hemi);

    const key = new THREE.DirectionalLight(0xfff4e6, 2.0);
    key.position.set(20, 32, 16);
    key.castShadow = true;
    key.shadow.mapSize.set(1024, 1024);
    key.shadow.camera.left = -30;
    key.shadow.camera.right = 30;
    key.shadow.camera.top = 30;
    key.shadow.camera.bottom = -30;
    key.shadow.camera.near = 1;
    key.shadow.camera.far = 90;
    key.shadow.bias = -0.0004;
    key.shadow.radius = 3;
    this.scene.add(key);
    this.keyLight = key;

    const rimCyan = new THREE.DirectionalLight(0x45d8c8, 0.8);
    rimCyan.position.set(-24, 12, -18);
    this.scene.add(rimCyan);

    const rimAmber = new THREE.PointLight(0xffa45c, 16, 70, 2);
    rimAmber.position.set(22, 7, 18);
    this.scene.add(rimAmber);

    const topFill = new THREE.PointLight(0x8fc7ff, 16, 60, 2);
    topFill.position.set(-4, 20, 4);
    this.scene.add(topFill);
  }

  _bindEvents() {
    this._resizeObserver = new ResizeObserver(() => this._resize());
    this._resizeObserver.observe(this.container);

    this.renderer.domElement.addEventListener('pointerdown', this._onPointerDown);
    this.renderer.domElement.addEventListener('pointerup', this._onPointerUp);
    this.renderer.domElement.addEventListener('pointermove', this._onPointerMove);
    this.renderer.domElement.addEventListener('pointerleave', this._onPointerLeave);
    this._onKeyDown = (event) => {
      if (event.key === 'Escape') {
        this.selectLayer(null);
      }
    };
    window.addEventListener('keydown', this._onKeyDown);
  }

  _onPointerDown = (event) => {
    if (event.button !== 0) return;
    this._pointerDown = { x: event.clientX, y: event.clientY };
  };

  _onPointerUp = (event) => {
    if (!this._pointerDown) return;
    const distance = Math.hypot(event.clientX - this._pointerDown.x, event.clientY - this._pointerDown.y);
    this._pointerDown = null;
    if (distance > 5) return;
    const hit = this._pick(event);
    if (hit) {
      this.selectLayer(hit.layerId, hit.element);
      this.callbacks.onSelectLayer?.(hit.layerId, hit.element);
    }
  };

  _onPointerMove = (event) => {
    if (this._pointerDown) return;
    window.clearTimeout(this._hoverTimer);
    this._hoverTimer = window.setTimeout(() => {
      const hit = this._pick(event);
      this.renderer.domElement.style.cursor = hit ? 'pointer' : 'grab';
    }, 70);
  };

  _onPointerLeave = () => {
    this.renderer.domElement.style.cursor = 'grab';
  };

  _pick(event) {
    if (!this.allMeshes.length) return null;
    const rect = this.renderer.domElement.getBoundingClientRect();
    const pointer = new THREE.Vector2(
      ((event.clientX - rect.left) / rect.width) * 2 - 1,
      -((event.clientY - rect.top) / rect.height) * 2 + 1
    );
    const raycaster = new THREE.Raycaster();
    raycaster.setFromCamera(pointer, this.camera);
    const intersects = raycaster.intersectObjects(this.allMeshes, false);
    for (const intersection of intersects) {
      const object = intersection.object;
      if (!object.visible) continue;
      let node = object;
      while (node && !node.userData.layerId) {
        node = node.parent;
      }
      if (node?.userData.layerId && this.layerGroups.get(node.userData.layerId)?.visible) {
        return {
          layerId: node.userData.layerId,
          element: node.userData.elementName || object.name,
        };
      }
    }
    return null;
  }

  loadScene(sceneData, options = {}) {
    this.sceneData = sceneData;
    this.settings = { ...this.settings, ...(options.settings || {}) };
    this.hiddenLayers = new Set(options.hiddenLayers || []);
    this.selectedLayerId = null;
    this.clearContent();

    this.contentGroup = new THREE.Group();
    this.contentGroup.name = 'svg-scene';
    this.scene.add(this.contentGroup);

    for (const layer of sceneData.layers || []) {
      const layerGroup = new THREE.Group();
      layerGroup.name = layer.name;
      layerGroup.userData = { layerId: layer.id, role: layer.role };
      this.contentGroup.add(layerGroup);
      this.layerGroups.set(layer.id, layerGroup);

      for (const element of layer.elements || []) {
        if (element.type === 'solid') {
          this._buildSolid(element, layer, layerGroup);
        } else if (element.type === 'stroke') {
          this._buildStroke(element, layer, layerGroup);
        } else if (element.type === 'label') {
          this._buildLabel(element, layer, layerGroup);
        }
      }
    }

    this._buildFlowParticles();
    this._applyElevation();
    this._applyDepth();
    this._applyVisibility();
    this._updateMetrics();
    this.frameScene(false);
    this.selectLayer(options.selectedLayerId || null, null, false);
  }

  clearContent() {
    if (this.selectionHelper) {
      this.scene.remove(this.selectionHelper);
      this.selectionHelper.geometry?.dispose();
      this.selectionHelper.material?.dispose();
      this.selectionHelper = null;
    }
    if (this.contentGroup) {
      this.contentGroup.traverse((object) => {
        if (object.geometry) object.geometry.dispose();
        const materials = Array.isArray(object.material) ? object.material : [object.material];
        materials.filter(Boolean).forEach(disposeMaterial);
      });
      this.scene.remove(this.contentGroup);
    }
    if (this.flowPoints) {
      this.flowPoints.geometry.dispose();
      this.flowPoints.material.map?.dispose();
      this.flowPoints.material.dispose();
      this.flowPoints = null;
    }
    this.labelRenderer.domElement.replaceChildren();
    this.layerGroups.clear();
    this.allMeshes = [];
    this.elevationItems = [];
    this.depthMeshes = [];
    this.spinGroups = [];
    this.statusMaterials = [];
    this.labelObjects = [];
    this.flowSources = [];
    this.flowParticles = [];
  }

  _buildSolid(element, layer, layerGroup) {
    if (!element.solids?.length) return;
    const bounds = { minX: Infinity, minY: Infinity, maxX: -Infinity, maxY: -Infinity };
    for (const solid of element.solids) {
      for (const point of solid.outer || []) {
        bounds.minX = Math.min(bounds.minX, point.x);
        bounds.maxX = Math.max(bounds.maxX, point.x);
        bounds.minY = Math.min(bounds.minY, point.y);
        bounds.maxY = Math.max(bounds.maxY, point.y);
      }
    }
    if (!Number.isFinite(bounds.minX)) return;
    const cx = (bounds.minX + bounds.maxX) / 2;
    const cy = (bounds.minY + bounds.maxY) / 2;

    const pivot = new THREE.Group();
    pivot.position.set(cx, element.elevation, -cy);
    pivot.userData = {
      layerId: layer.id,
      elementId: element.id,
      elementName: element.name,
      role: element.role,
      baseElevation: element.elevation,
      kind: 'solid',
    };
    pivot.name = element.name || element.id;
    this.elevationItems.push({ object: pivot, baseElevation: element.elevation });
    layerGroup.add(pivot);

    const materialPreset = MATERIAL_PRESETS[element.material] || MATERIAL_PRESETS.painted;
    const isTransparent = element.opacity < 0.99;
    const makeMaterial = (color) => {
      const material = new THREE.MeshStandardMaterial({
        color: new THREE.Color(color || '#8a99a6'),
        metalness: materialPreset.metalness,
        roughness: materialPreset.roughness,
        envMapIntensity: materialPreset.envMapIntensity,
        transparent: isTransparent,
        opacity: isTransparent ? element.opacity : 1,
      });
      if (element.material === 'emissive') {
        material.emissive = new THREE.Color(color || '#4fd6c2');
        material.emissiveIntensity = 0.85;
        material.roughness = 0.28;
      }
      if (element.status) {
        const statusColor = element.status === 'warning' ? 0xffb44c : 0x4fd6c2;
        material.emissive = new THREE.Color(statusColor);
        material.emissiveIntensity = 0.35;
        this.statusMaterials.push({
          material,
          base: element.material === 'emissive' ? 0.9 : 0.2,
          status: element.status,
          phase: this.statusMaterials.length * 0.7,
        });
      }
      return material;
    };

    const topMaterial = makeMaterial(element.topColor || element.color);
    const sideMaterial = makeMaterial(element.color);
    sideMaterial.roughness = Math.min(1, sideMaterial.roughness + 0.08);

    for (const solid of element.solids) {
      if (!solid.outer || solid.outer.length < 3) continue;
      const outerPoints = solid.outer.map((point) => new THREE.Vector2(point.x, point.y));
      const shape = new THREE.Shape(outerPoints);
      for (const hole of solid.holes || []) {
        if (hole.length >= 3) {
          shape.holes.push(new THREE.Path(hole.map((point) => new THREE.Vector2(point.x, point.y))));
        }
      }
      const depth = Math.max(0.02, element.depth || 0.1);
      const bevel = depth > 0.14;
      const bevelSize = bevel ? Math.min(0.035, depth * 0.1) : 0;
      const geometry = new THREE.ExtrudeGeometry(shape, {
        depth,
        steps: 1,
        curveSegments: 1,
        bevelEnabled: bevel,
        bevelThickness: bevelSize,
        bevelSize,
        bevelSegments: 1,
      });
      geometry.translate(-cx, -cy, 0);
      geometry.computeVertexNormals();

      const mesh = new THREE.Mesh(geometry, [topMaterial, sideMaterial]);
      mesh.rotation.x = -Math.PI / 2;
      mesh.castShadow = true;
      mesh.receiveShadow = true;
      mesh.userData = pivot.userData;
      mesh.name = element.name || element.id;
      this.allMeshes.push(mesh);
      this.depthMeshes.push(mesh);
      pivot.add(mesh);

      if (element.material !== 'emissive' && !isTransparent) {
        const edges = new THREE.LineSegments(
          new THREE.EdgesGeometry(geometry, 38),
          new THREE.LineBasicMaterial({
            color: 0x07131b,
            transparent: true,
            opacity: 0.3,
            depthWrite: false,
          })
        );
        edges.renderOrder = 2;
        mesh.add(edges);
      }
    }

    if (element.spin) {
      pivot.userData.spinSpeed = 1.4 + (element.id.length % 7) * 0.22;
      this.spinGroups.push(pivot);
    }
  }

  _buildStroke(element, layer, layerGroup) {
    if (!element.points || element.points.length < 2) return;
    const points = [];
    let previous = null;
    for (const point of element.points) {
      if (previous && Math.abs(previous.x - point.x) < 1e-6 && Math.abs(previous.y - point.y) < 1e-6) {
        continue;
      }
      points.push(new THREE.Vector3(point.x, 0, -point.y));
      previous = point;
    }
    if (element.closed && points.length > 2) {
      const first = points[0];
      const last = points[points.length - 1];
      if (first.distanceTo(last) < 1e-6) points.pop();
    }
    if (points.length < 2) return;

    const curve =
      points.length === 2
        ? new THREE.LineCurve3(points[0], points[1])
        : new THREE.CatmullRomCurve3(points, Boolean(element.closed), 'centripetal', 0.5);
    const radius = Math.max(0.035, element.strokeWidth || 0.08);
    const tubularSegments = clamp(Math.round(points.length * 5), 12, 180);
    const geometry = new THREE.TubeGeometry(curve, tubularSegments, radius, 8, Boolean(element.closed));
    const preset = MATERIAL_PRESETS[element.material] || MATERIAL_PRESETS.metal;
    const material = new THREE.MeshStandardMaterial({
      color: new THREE.Color(element.color || '#8fb0c3'),
      metalness: preset.metalness,
      roughness: Math.min(0.8, preset.roughness + 0.06),
      envMapIntensity: preset.envMapIntensity,
      transparent: element.opacity < 0.99,
      opacity: element.opacity ?? 1,
    });
    if (element.status) {
      material.emissive = new THREE.Color(element.status === 'warning' ? 0xffb44c : 0x4fd6c2);
      material.emissiveIntensity = 0.18;
      this.statusMaterials.push({
        material,
        base: 0.16,
        status: element.status,
        phase: this.statusMaterials.length * 0.7,
      });
    }
    const mesh = new THREE.Mesh(geometry, material);
    mesh.position.y = element.elevation;
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    mesh.userData = {
      layerId: layer.id,
      elementId: element.id,
      elementName: element.name,
      role: element.role,
      baseElevation: element.elevation,
      kind: 'stroke',
    };
    mesh.name = element.name || element.id;
    this.elevationItems.push({ object: mesh, baseElevation: element.elevation });
    this.allMeshes.push(mesh);
    layerGroup.add(mesh);

    if (element.flow) {
      this.flowSources.push({
        curve,
        layerId: layer.id,
        baseElevation: element.elevation,
        status: element.status,
        radius,
        length: curve.getLength(),
      });
    }
  }

  _buildLabel(element, layer, layerGroup) {
    const div = document.createElement('div');
    const major = (element.fontSize || 0) >= 0.5;
    div.className = `scene-label${major ? ' scene-label--major' : ''}`;
    if (element.status) div.classList.add(`scene-label--${element.status}`);
    div.style.setProperty('--label-color', element.color || '#dbe7ee');
    const inner = document.createElement('span');
    inner.className = 'scene-label__inner';
    inner.style.setProperty(
      '--label-shift',
      element.align === 'start' ? '50%' : element.align === 'end' ? '-50%' : '0%'
    );
    const tick = document.createElement('span');
    tick.className = 'scene-label__tick';
    const text = document.createElement('span');
    text.className = 'scene-label__text';
    text.textContent = element.text || '';
    inner.append(tick, text);
    div.append(inner);

    const anchor = element.points?.[0] || {};
    const labelX = Number.isFinite(element.x) ? element.x : anchor.x;
    const labelY = Number.isFinite(element.y) ? element.y : anchor.y;
    if (!Number.isFinite(labelX) || !Number.isFinite(labelY)) return;

    const object = new CSS2DObject(div);
    object.position.set(labelX, element.elevation, -labelY);
    object.userData = {
      layerId: layer.id,
      elementId: element.id,
      elementName: element.name,
      baseElevation: element.elevation,
      kind: 'label',
    };
    this.elevationItems.push({ object, baseElevation: element.elevation });
    this.labelObjects.push({ object, layerId: layer.id });
    layerGroup.add(object);
  }

  _buildFlowParticles() {
    if (!this.flowSources.length) return;
    const MAX_PARTICLES = 260;
    const particles = [];
    for (const source of this.flowSources) {
      const count = clamp(Math.round(source.length / 2.8), 2, 9);
      for (let i = 0; i < count; i += 1) {
        if (particles.length >= MAX_PARTICLES) break;
        particles.push({
          curve: source.curve,
          layerId: source.layerId,
          baseElevation: source.baseElevation,
          radius: source.radius,
          status: source.status,
          offset: (i / count + Math.random() * 0.06) % 1,
          speed: 0.055 + Math.random() * 0.035,
        });
      }
    }
    if (!particles.length) return;

    const positions = new Float32Array(particles.length * 3);
    const colors = new Float32Array(particles.length * 3);
    const cyan = new THREE.Color('#58e0cc');
    const amber = new THREE.Color('#ffb44c');
    for (let i = 0; i < particles.length; i += 1) {
      const color = particles[i].status === 'warning' ? amber : cyan;
      colors[i * 3] = color.r;
      colors[i * 3 + 1] = color.g;
      colors[i * 3 + 2] = color.b;
    }
    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3));
    const texture = createParticleTexture();
    const material = new THREE.PointsMaterial({
      size: 0.58,
      map: texture,
      vertexColors: true,
      transparent: true,
      opacity: 0.9,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
      sizeAttenuation: true,
    });
    const points = new THREE.Points(geometry, material);
    points.frustumCulled = false;
    points.renderOrder = 5;
    this.contentGroup.add(points);
    this.flowPoints = points;
    this.flowParticles = particles;
  }

  _applyElevation() {
    const spacing = this.settings.spacing;
    for (const item of this.elevationItems) {
      item.object.position.y = item.baseElevation * spacing;
    }
    if (this.selectionHelper) {
      this.selectLayer(this.selectedLayerId, null, false);
    }
  }

  _applyDepth() {
    const depth = this.settings.depth;
    for (const mesh of this.depthMeshes) {
      mesh.scale.z = depth;
    }
  }

  _applyVisibility() {
    for (const [layerId, group] of this.layerGroups) {
      group.visible = !this.hiddenLayers.has(layerId);
    }
    for (const { object, layerId } of this.labelObjects) {
      object.visible = this.settings.labels && !this.hiddenLayers.has(layerId);
    }
    if (this.grid) this.grid.visible = this.settings.grid;
    if (this.rings) this.rings.visible = this.settings.grid;
    if (this.flowPoints) this.flowPoints.visible = this.settings.flow;
    this.controls.autoRotate = this.settings.autoRotate;
  }

  updateSettings(nextSettings) {
    this.settings = { ...this.settings, ...nextSettings };
    this._applyElevation();
    this._applyDepth();
    this._applyVisibility();
  }

  setLayerVisibility(layerId, visible) {
    if (visible) {
      this.hiddenLayers.delete(layerId);
    } else {
      this.hiddenLayers.add(layerId);
    }
    const group = this.layerGroups.get(layerId);
    if (group) group.visible = visible;
    for (const { object, layerId: labelLayerId } of this.labelObjects) {
      if (labelLayerId === layerId) {
        object.visible = this.settings.labels && visible;
      }
    }
    if (this.selectedLayerId === layerId && !visible) {
      this.selectLayer(null);
    }
  }

  setHiddenLayers(hiddenLayers) {
    this.hiddenLayers = new Set(hiddenLayers);
    this._applyVisibility();
  }

  selectLayer(layerId, elementName = null, notify = true) {
    this.selectedLayerId = layerId;
    if (this.selectionHelper) {
      this.scene.remove(this.selectionHelper);
      this.selectionHelper.geometry?.dispose();
      this.selectionHelper.material?.dispose();
      this.selectionHelper = null;
    }
    if (!layerId) {
      if (notify) this.callbacks.onSelectLayer?.(null, null);
      return;
    }
    const group = this.layerGroups.get(layerId);
    if (!group) return;
    const box = new THREE.Box3().setFromObject(group);
    if (!box.isEmpty()) {
      this.selectionHelper = new THREE.Box3Helper(box, 0x54e6cf);
      this.selectionHelper.material.transparent = true;
      this.selectionHelper.material.opacity = 0.55;
      this.selectionHelper.material.depthWrite = false;
      this.scene.add(this.selectionHelper);
    }
    if (notify) this.callbacks.onSelectLayer?.(layerId, elementName);
  }

  focusLayer(layerId) {
    const group = this.layerGroups.get(layerId);
    if (!group) return;
    const box = new THREE.Box3().setFromObject(group);
    if (box.isEmpty()) return;
    const center = box.getCenter(new THREE.Vector3());
    const size = box.getSize(new THREE.Vector3());
    const distance = clamp(Math.max(size.x, size.y, size.z) * 2.4, 8, 70);
    const direction = this.camera.position.clone().sub(this.controls.target).normalize();
    const position = center.clone().add(direction.multiplyScalar(distance));
    this._tweenCamera(position, center, 0.7);
  }

  frameScene(animate = true) {
    const group = this.contentGroup;
    if (!group) return;
    const box = new THREE.Box3().setFromObject(group);
    if (box.isEmpty()) {
      this._setCamera(new THREE.Vector3(30, 26, 34), new THREE.Vector3(0, 2, 0), animate);
      return;
    }
    this._fitBox(box, new THREE.Vector3(0.95, 0.72, 1.15), 1.1, animate);
  }

  setView(view, animate = true) {
    const box = new THREE.Box3().setFromObject(this.contentGroup);
    if (box.isEmpty()) return;
    const directions = {
      iso: new THREE.Vector3(0.95, 0.8, 1.15),
      top: new THREE.Vector3(0.001, 1, 0.18),
      front: new THREE.Vector3(0, 0.38, 1),
      side: new THREE.Vector3(1, 0.38, 0.08),
    };
    this._fitBox(box, directions[view] || directions.iso, 1.25, animate);
  }

  _fitBox(box, direction, padding, animate) {
    const center = box.getCenter(new THREE.Vector3());
    const size = box.getSize(new THREE.Vector3());
    const vFov = THREE.MathUtils.degToRad(this.camera.fov);
    const hFov = 2 * Math.atan(Math.tan(vFov / 2) * this.camera.aspect);
    const distV = size.y / (2 * Math.tan(vFov / 2));
    const distH = size.x / (2 * Math.tan(hFov / 2));
    const distDepth = size.z * 0.7;
    const distance = clamp(Math.max(distV, distH, distDepth) * padding, 12, 95);
    const position = center.clone().add(direction.clone().normalize().multiplyScalar(distance));
    this._setCamera(position, center, animate);
  }

  _setCamera(position, target, animate) {
    if (!animate) {
      this.camera.position.copy(position);
      this.controls.target.copy(target);
      this.controls.update();
      return;
    }
    this._tweenCamera(position, target, 0.65);
  }

  _tweenCamera(position, target, duration = 0.6) {
    this.cameraTween = {
      fromPosition: this.camera.position.clone(),
      toPosition: position.clone(),
      fromTarget: this.controls.target.clone(),
      toTarget: target.clone(),
      startedAt: performance.now(),
      duration: duration * 1000,
    };
  }

  _updateTween(now) {
    if (!this.cameraTween) return;
    const t = clamp((now - this.cameraTween.startedAt) / this.cameraTween.duration, 0, 1);
    const eased = 1 - Math.pow(1 - t, 3);
    this.camera.position.lerpVectors(this.cameraTween.fromPosition, this.cameraTween.toPosition, eased);
    this.controls.target.lerpVectors(this.cameraTween.fromTarget, this.cameraTween.toTarget, eased);
    if (t >= 1) this.cameraTween = null;
  }

  resetView() {
    this.frameScene(true);
  }

  screenshot(filename = 'svg2three-scene.png') {
    const helper = this.selectionHelper;
    const helperVisible = helper?.visible;
    if (helper) helper.visible = false;

    const previousAlpha = this.renderer.getClearAlpha();
    this.renderer.setClearColor(0x050b10, 1);
    this.renderer.render(this.scene, this.camera);

    const glCanvas = this.renderer.domElement;
    const width = Math.max(1, this.container.clientWidth);
    const height = Math.max(1, this.container.clientHeight);
    const ratio = glCanvas.width / width;
    const output = document.createElement('canvas');
    output.width = glCanvas.width;
    output.height = glCanvas.height;
    const ctx = output.getContext('2d');
    ctx.setTransform(ratio, 0, 0, ratio, 0, 0);

    const background = ctx.createRadialGradient(width * 0.5, height * 0.32, 10, width * 0.5, height * 0.5, width * 0.72);
    background.addColorStop(0, '#0d2029');
    background.addColorStop(0.55, '#07131b');
    background.addColorStop(1, '#04090d');
    ctx.fillStyle = background;
    ctx.fillRect(0, 0, width, height);
    ctx.drawImage(glCanvas, 0, 0, width, height);

    const stageRect = this.container.getBoundingClientRect();
    for (const { object } of this.labelObjects) {
      const element = object.element;
      if (!object.visible || element.style.display === 'none') continue;
      const rect = element.getBoundingClientRect();
      const x = rect.left - stageRect.left;
      const y = rect.top - stageRect.top;
      if (rect.width === 0 || rect.height === 0) continue;
      const style = window.getComputedStyle(element);
      const major = element.classList.contains('scene-label--major');
      ctx.save();
      ctx.globalAlpha = Number(style.opacity) || 1;
      if (major) {
        ctx.fillStyle = style.color;
        ctx.font = `700 ${Number.parseFloat(style.fontSize) * 1.12}px ${style.fontFamily}`;
        ctx.textAlign = 'left';
        ctx.textBaseline = 'middle';
        ctx.fillText(element.innerText, x + 1, y + rect.height / 2);
      } else {
        this._roundRect(ctx, x, y, rect.width, rect.height, 2);
        ctx.fillStyle = 'rgba(4, 12, 17, 0.82)';
        ctx.fill();
        ctx.strokeStyle = 'rgba(79, 214, 194, 0.3)';
        ctx.lineWidth = 1;
        ctx.stroke();
        ctx.fillStyle = style.color;
        ctx.beginPath();
        ctx.arc(x + 7, y + rect.height / 2, 1.7, 0, Math.PI * 2);
        ctx.fill();
        ctx.font = `${Number.parseFloat(style.fontSize)}px ${style.fontFamily}`;
        ctx.textAlign = 'left';
        ctx.textBaseline = 'middle';
        ctx.fillText(element.innerText, x + 12, y + rect.height / 2 + 0.5);
      }
      ctx.restore();
    }

    ctx.save();
    ctx.globalAlpha = 0.55;
    ctx.fillStyle = '#7fa1ac';
    ctx.font = '9px "Cascadia Code", Consolas, monospace';
    ctx.textAlign = 'right';
    ctx.textBaseline = 'bottom';
    ctx.fillText('SVG FORGE / THREE.JS', width - 18, height - 16);
    ctx.restore();

    this.renderer.setClearColor(0x000000, previousAlpha);
    this.renderer.render(this.scene, this.camera);
    if (helper) helper.visible = helperVisible;

    const link = document.createElement('a');
    link.download = filename;
    link.href = output.toDataURL('image/png');
    link.click();
  }

  _roundRect(ctx, x, y, width, height, radius) {
    const r = Math.min(radius, width / 2, height / 2);
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.arcTo(x + width, y, x + width, y + height, r);
    ctx.arcTo(x + width, y + height, x, y + height, r);
    ctx.arcTo(x, y + height, x, y, r);
    ctx.arcTo(x, y, x + width, y, r);
    ctx.closePath();
  }

  _updateMetrics() {
    let triangles = 0;
    let meshes = 0;
    this.contentGroup.traverse((object) => {
      if (object.isMesh) {
        meshes += 1;
        const geometry = object.geometry;
        if (geometry?.index) {
          triangles += geometry.index.count / 3;
        } else if (geometry?.attributes?.position) {
          triangles += geometry.attributes.position.count / 3;
        }
      }
    });
    this.callbacks.onMetrics?.({
      triangles: Math.round(triangles),
      meshes,
      layers: this.layerGroups.size,
    });
  }

  _resize() {
    const width = Math.max(1, this.container.clientWidth);
    const height = Math.max(1, this.container.clientHeight);
    this.camera.aspect = width / height;
    this.camera.updateProjectionMatrix();
    this.renderer.setSize(width, height, false);
    this.labelRenderer.setSize(width, height);
  }

  _clampLabels() {
    if (!this.labelObjects.length) return;
    const width = this.container.clientWidth;
    const height = this.container.clientHeight;
    const entries = [];

    for (const { object } of this.labelObjects) {
      const element = object.element;
      if (element.style.display === 'none' || !object.visible) continue;
      const labelWidth = object.userData.labelWidth || (object.userData.labelWidth = element.offsetWidth || 80);
      const labelHeight =
        object.userData.labelHeight || (object.userData.labelHeight = element.offsetHeight || 18);
      this._labelProjection.setFromMatrixPosition(object.matrixWorld).project(this.camera);
      if (this._labelProjection.z < -1 || this._labelProjection.z > 1) continue;
      const screenX = (this._labelProjection.x * 0.5 + 0.5) * width;
      const screenY = (-this._labelProjection.y * 0.5 + 0.5) * height;
      const major = element.classList.contains('scene-label--major');
      const warning = element.classList.contains('scene-label--warning');
      entries.push({
        element,
        screenX,
        screenY,
        labelWidth,
        labelHeight,
        priority: major ? 3 : warning ? 2 : 1,
      });
    }

    entries.sort((a, b) => b.priority - a.priority || a.screenY - b.screenY);
    const placed = [];
    for (const entry of entries) {
      const marginX = Math.min(190, entry.labelWidth + 14);
      const minX = marginX;
      const maxX = Math.max(minX, width - marginX);
      const minY = entry.labelHeight + 8;
      const maxY = Math.max(minY, height - entry.labelHeight - 66);
      const x = clamp(entry.screenX, minX, maxX);
      const baseY = clamp(entry.screenY, minY, maxY);
      const step = entry.labelHeight + 5;
      const offsets = [0, step, -step, step * 2, -step * 2, step * 3, -step * 3];
      let y = baseY;
      let rect = null;

      for (const offset of offsets) {
        const candidateY = clamp(baseY + offset, minY, maxY);
        const candidate = {
          left: x - entry.labelWidth / 2 - 3,
          right: x + entry.labelWidth / 2 + 3,
          top: candidateY - entry.labelHeight / 2 - 3,
          bottom: candidateY + entry.labelHeight / 2 + 3,
        };
        const overlap = placed.some(
          (other) =>
            candidate.left < other.right &&
            candidate.right > other.left &&
            candidate.top < other.bottom &&
            candidate.bottom > other.top
        );
        if (!overlap) {
          y = candidateY;
          rect = candidate;
          break;
        }
      }

      if (!rect) {
        rect = {
          left: x - entry.labelWidth / 2 - 3,
          right: x + entry.labelWidth / 2 + 3,
          top: baseY - entry.labelHeight / 2 - 3,
          bottom: baseY + entry.labelHeight / 2 + 3,
        };
      }
      placed.push(rect);
      const dx = x - entry.screenX;
      const dy = y - entry.screenY;
      entry.element.style.translate = `${dx.toFixed(1)}px ${dy.toFixed(1)}px`;
    }
  }

  _updateFlow(elapsed) {
    if (!this.flowPoints || !this.settings.flow) return;
    const positions = this.flowPoints.geometry.attributes.position;
    for (let i = 0; i < this.flowParticles.length; i += 1) {
      const particle = this.flowParticles[i];
      if (this.hiddenLayers.has(particle.layerId)) {
        positions.setXYZ(i, 0, -999, 0);
        continue;
      }
      const t = (elapsed * particle.speed + particle.offset) % 1;
      const point = particle.curve.getPointAt(t);
      positions.setXYZ(
        i,
        point.x,
        point.y + particle.baseElevation * this.settings.spacing + particle.radius + 0.05,
        point.z
      );
    }
    positions.needsUpdate = true;
  }

  _updateStatus(elapsed) {
    for (const item of this.statusMaterials) {
      const pulse = 0.5 + 0.5 * Math.sin(elapsed * 2.6 + item.phase);
      const strength = item.status === 'warning' ? 1.05 : 0.55;
      item.material.emissiveIntensity = item.base + pulse * strength;
    }
  }

  _animate = () => {
    this._raf = requestAnimationFrame(this._animate);
    const now = performance.now();
    const delta = Math.min(0.05, (now - this._lastFrameAt) / 1000);
    const elapsed = (now - this._startedAt) / 1000;
    this._lastFrameAt = now;

    this._updateTween(now);
    this.controls.autoRotate = this.settings.autoRotate && !this.cameraTween;
    this.controls.update();

    for (const group of this.spinGroups) {
      group.rotation.y += delta * (group.userData.spinSpeed || 1.2);
    }
    this._updateFlow(elapsed);
    this._updateStatus(elapsed);

    this.renderer.render(this.scene, this.camera);
    this.labelRenderer.render(this.scene, this.camera);
    this._clampLabels();

    this._fpsFrames += 1;
    const fpsWindow = now - this._fpsWindowStart;
    if (fpsWindow >= 1000) {
      this.callbacks.onFps?.(Math.round((this._fpsFrames * 1000) / fpsWindow));
      this._fpsFrames = 0;
      this._fpsWindowStart = now;
    }
  };

  dispose() {
    cancelAnimationFrame(this._raf);
    this._resizeObserver?.disconnect();
    window.clearTimeout(this._hoverTimer);
    window.removeEventListener('keydown', this._onKeyDown);
    this.renderer.domElement.removeEventListener('pointerdown', this._onPointerDown);
    this.renderer.domElement.removeEventListener('pointerup', this._onPointerUp);
    this.renderer.domElement.removeEventListener('pointermove', this._onPointerMove);
    this.renderer.domElement.removeEventListener('pointerleave', this._onPointerLeave);
    this.clearContent();
    this.controls.dispose();
    this.environmentTexture?.dispose();
    this.renderer.dispose();
    this.renderer.domElement.remove();
    this.labelRenderer.domElement.remove();
  }
}

export { DEFAULT_SETTINGS };



