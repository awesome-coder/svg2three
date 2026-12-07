import React from 'react';
import { Skeleton, Tag } from 'antd';
import { ArrowUpOutlined, ExperimentOutlined } from '@ant-design/icons';
import { api } from '../api.js';

export default function SampleRail({ samples, activeId, loading, onSelect }) {
  return (
    <section className="panel sample-panel">
      <div className="panel-heading">
        <div className="panel-heading-label">
          <span className="panel-index">01</span>
          <span>场景样本</span>
          <span className="panel-count">{String(samples.length).padStart(2, '0')}</span>
        </div>
        <span className="panel-kicker">INDUSTRIAL SET</span>
      </div>

      {loading && samples.length === 0 ? (
        <div className="sample-grid">
          {[0, 1, 2, 3].map((item) => (
            <div className="sample-card is-skeleton" key={item}>
              <Skeleton active paragraph={{ rows: 2 }} title={false} />
            </div>
          ))}
        </div>
      ) : (
        <div className="sample-grid">
          {samples.map((sample, index) => {
            const active = activeId === sample.id;
            return (
              <button
                type="button"
                key={sample.id}
                className={`sample-card${active ? ' is-active' : ''}`}
                style={{ '--sample-accent': sample.accent }}
                onClick={() => onSelect(sample.id)}
              >
                <span className="sample-thumb">
                  <img src={api.imageUrl(sample.id)} alt={`${sample.name} 预览`} />
                  <span className="sample-scan" />
                  <span className="sample-code">{sample.code}</span>
                  <span className="sample-open">
                    <ArrowUpOutlined rotate={45} />
                  </span>
                </span>
                <span className="sample-body">
                  <span className="sample-name">{sample.name}</span>
                  <span className="sample-meta">
                    <span>{sample.elements} 元素</span>
                    <span>{sample.layers} 图层</span>
                    {sample.pipes > 0 && <span>{sample.pipes} 管线</span>}
                  </span>
                  <span className="sample-tags">
                    {sample.tags.slice(0, 3).map((tag) => (
                      <Tag key={tag} bordered={false}>
                        {tag}
                      </Tag>
                    ))}
                  </span>
                </span>
                <span className="sample-index">0{index + 1}</span>
              </button>
            );
          })}
        </div>
      )}

      <div className="sample-hint">
        <ExperimentOutlined />
        <span>点击样本载入 SVG，拖拽 / 滚轮可检查三维结构</span>
      </div>
    </section>
  );
}
