const API_BASE = import.meta.env.VITE_API_BASE || '/api';

async function request(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: {
      Accept: 'application/json',
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...options.headers,
    },
    ...options,
  });

  if (!response.ok) {
    let message = `请求失败 (${response.status})`;
    try {
      const body = await response.json();
      message = body.message || body.error || message;
    } catch {
      // Keep the HTTP status message.
    }
    throw new Error(message);
  }

  if (response.status === 204) {
    return null;
  }
  return response.json();
}

export const api = {
  samples() {
    return request('/samples');
  },
  sample(id) {
    return request(`/samples/${encodeURIComponent(id)}`);
  },
  compileScene({ svg, name, description }) {
    return request('/scene', {
      method: 'POST',
      body: JSON.stringify({ svg, name, description }),
    });
  },
  compileSample(id) {
    return request(`/scene/sample/${encodeURIComponent(id)}`, { method: 'POST' });
  },
  imageUrl(id) {
    return `${API_BASE}/samples/${encodeURIComponent(id)}/image`;
  },
  pointValues() {
    return request('/points/values');
  },
  points() {
    return request('/points');
  },
  writePoint(tag, value, options = {}) {
    return request(`/points/${encodeURIComponent(tag)}`, {
      method: 'PUT',
      body: JSON.stringify({
        value,
        quality: options.quality,
        source: options.source || 'hmi',
      }),
    });
  },
  writePoints(values, options = {}) {
    return request('/points/values', {
      method: 'POST',
      body: JSON.stringify({
        values,
        quality: options.quality,
        source: options.source || 'hmi',
      }),
    });
  },
  pointStreamUrl() {
    return `${API_BASE}/points/stream`;
  },
};

export { API_BASE };
