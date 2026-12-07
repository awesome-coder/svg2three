export const ROLE_META = {
  base: { label: '基底', color: '#597b8c' },
  floor: { label: '地坪', color: '#597b8c' },
  frame: { label: '结构', color: '#6f8a9b' },
  panel: { label: '面板', color: '#4e6d80' },
  pipe: { label: '管路', color: '#68c9d8' },
  device: { label: '设备', color: '#f0b44c' },
  motor: { label: '电机', color: '#f0b44c' },
  tank: { label: '储罐', color: '#7aa9bb' },
  valve: { label: '阀门', color: '#e0a33a' },
  detail: { label: '细节', color: '#a9bac5' },
  accent: { label: '标识', color: '#ffd166' },
  glow: { label: '指示', color: '#57e0c6' },
  glass: { label: '玻璃', color: '#79c8d8' },
  rubber: { label: '胶带', color: '#5b6d7a' },
  part: { label: '标注', color: '#8fa9ba' },
};

export function roleLabel(role) {
  return ROLE_META[role]?.label || role || '图元';
}

export function roleColor(role) {
  return ROLE_META[role]?.color || '#7f96a6';
}

export const DEFAULT_VIEW_SETTINGS = {
  spacing: 1.15,
  depth: 1,
  labels: true,
  flow: true,
  grid: true,
  autoRotate: true,
};
