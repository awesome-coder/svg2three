import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api.js';

/**
 * Subscribes to the backend point bus via SSE and keeps an up-to-date
 * tag -> PointValue map. The same endpoints are usable by external systems.
 */
export function usePointStream() {
  const [values, setValues] = useState({});
  const [connected, setConnected] = useState(false);
  const [lastEventAt, setLastEventAt] = useState(null);
  const [error, setError] = useState(null);
  const sourceRef = useRef(null);

  const reload = useCallback(async () => {
    try {
      const snapshot = await api.pointValues();
      setValues(snapshot.values || {});
      setLastEventAt(Date.now());
    } catch (err) {
      setError(err.message || '点值接口不可用');
    }
  }, []);

  useEffect(() => {
    const source = new EventSource(api.pointStreamUrl());
    sourceRef.current = source;
    source.onopen = () => {
      setConnected(true);
      setError(null);
    };
    source.addEventListener('snapshot', (event) => {
      try {
        const snapshot = JSON.parse(event.data);
        setValues(snapshot.values || {});
        setLastEventAt(Date.now());
      } catch {
        // Ignore malformed events; the next snapshot will repair state.
      }
    });
    source.addEventListener('point', (event) => {
      try {
        const update = JSON.parse(event.data);
        if (!update?.tag) return;
        setValues((current) => ({ ...current, [update.tag]: update }));
        setLastEventAt(Date.now());
      } catch {
        // Ignore malformed events.
      }
    });
    source.onerror = () => {
      setConnected(false);
      setError('SSE 连接中断，浏览器会自动重连');
    };
    return () => {
      source.close();
      sourceRef.current = null;
    };
  }, []);

  return { values, connected, lastEventAt, error, reload };
}
