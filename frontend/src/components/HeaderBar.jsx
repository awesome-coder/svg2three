import React, { useEffect, useState } from 'react';
import { Badge, Tooltip } from 'antd';
import { ApiOutlined, CloudServerOutlined } from '@ant-design/icons';
import { BrandMark } from './BrandMark.jsx';

function formatTime(date) {
  return date.toLocaleTimeString('zh-CN', { hour12: false });
}

export default function HeaderBar({ online, activeName, pointConnected, pointCount, onOpenPoints }) {
  const [clock, setClock] = useState(() => formatTime(new Date()));

  useEffect(() => {
    const timer = window.setInterval(() => setClock(formatTime(new Date())), 1000);
    return () => window.clearInterval(timer);
  }, []);

  return (
    <header className="topbar">
      <div className="brand">
        <BrandMark />
        <div className="brand-copy">
          <div className="brand-title">
            SVG<span>·</span>FORGE
          </div>
          <div className="brand-subtitle">工业组态三维引擎</div>
        </div>
      </div>

      <div className="topbar-divider" />

      <div className="topbar-path">
        <span className="path-root">WORKSPACE</span>
        <span className="path-slash">/</span>
        <span className="path-current">{activeName || 'SVG SCENE'}</span>
        <span className="path-badge">DEMO</span>
      </div>

      <div className="topbar-spacer" />

      <div className="topbar-status">
        <button
          type="button"
          className={`point-bus-button${pointConnected ? ' is-live' : ''}`}
          onClick={onOpenPoints}
        >
          <span className="point-bus-dot" />
          <ApiOutlined />
          <span>POINT BUS</span>
          <b>{pointCount || 0}</b>
        </button>
        <Tooltip title={online ? 'Spring Boot API 已连接' : '正在连接后端 API'}>
          <span className={`status-pill ${online ? 'is-online' : 'is-offline'}`}>
            <Badge status={online ? 'success' : 'processing'} />
            {online ? 'API ONLINE' : 'CONNECTING'}
          </span>
        </Tooltip>
        <span className="topbar-clock">
          <CloudServerOutlined /> SYS {clock}
        </span>
        <span className="version-chip">v0.1.0</span>
      </div>
    </header>
  );
}
