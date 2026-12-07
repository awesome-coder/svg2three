import React, { useMemo } from 'react';
import { Button, Empty, Tag, Tooltip } from 'antd';
import {
  AimOutlined,
  EyeInvisibleOutlined,
  EyeOutlined,
  NodeIndexOutlined,
} from '@ant-design/icons';
import { roleColor, roleLabel } from '../constants.js';

function countTypes(elements) {
  return elements.reduce(
    (acc, element) => {
      acc[element.type] = (acc[element.type] || 0) + 1;
      return acc;
    },
    { solid: 0, stroke: 0, label: 0 }
  );
}

export default function LayerPanel({
  layers = [],
  selectedLayerId,
  hiddenLayers,
  onSelectLayer,
  onToggleLayer,
  onShowAll,
  onFocusLayer,
}) {
  const selectedLayer = useMemo(
    () => layers.find((layer) => layer.id === selectedLayerId) || null,
    [layers, selectedLayerId]
  );
  const selectedStats = useMemo(() => {
    if (!selectedLayer) return null;
    const types = countTypes(selectedLayer.elements || []);
    const elevations = (selectedLayer.elements || [])
      .map((element) => element.elevation)
      .filter((value) => Number.isFinite(value));
    const depths = (selectedLayer.elements || [])
      .map((element) => element.depth)
      .filter((value) => Number.isFinite(value));
    return {
      ...types,
      elevation: elevations.length ? Math.min(...elevations) : 0,
      depth: depths.length ? Math.max(...depths) : 0,
      names: (selectedLayer.elements || [])
        .map((element) => element.name)
        .filter(Boolean)
        .filter((name, index, all) => all.indexOf(name) === index)
        .slice(0, 5),
    };
  }, [selectedLayer]);

  return (
    <section className="panel layer-panel">
      <div className="panel-heading">
        <div className="panel-heading-label">
          <span className="panel-index">03</span>
          <span>图层结构</span>
          <span className="panel-count">{String(layers.length).padStart(2, '0')}</span>
        </div>
        {hiddenLayers.size > 0 ? (
          <Button type="link" size="small" onClick={onShowAll}>
            全部显示
          </Button>
        ) : (
          <span className="panel-kicker">ELEVATION MAP</span>
        )}
      </div>

      <div className="layer-list">
        {layers.length === 0 ? (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无图层" />
        ) : (
          layers.map((layer, index) => {
            const hidden = hiddenLayers.has(layer.id);
            const selected = selectedLayerId === layer.id;
            const types = countTypes(layer.elements || []);
            return (
              <div
                key={layer.id}
                role="button"
                tabIndex={0}
                className={`layer-row${selected ? ' is-selected' : ''}${hidden ? ' is-hidden' : ''}`}
                style={{ '--layer-color': layer.color || roleColor(layer.role) }}
                onClick={() => onSelectLayer(layer.id)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter' || event.key === ' ') onSelectLayer(layer.id);
                }}
              >
                <span className="layer-order">{String(index + 1).padStart(2, '0')}</span>
                <span className="layer-rail">
                  <span className="layer-swatch" />
                </span>
                <span className="layer-copy">
                  <span className="layer-name">{layer.name}</span>
                  <span className="layer-meta">
                    <span>{roleLabel(layer.role)}</span>
                    <span>{types.solid} 实体</span>
                    {types.stroke > 0 && <span>{types.stroke} 线</span>}
                    {types.label > 0 && <span>{types.label} 标注</span>}
                  </span>
                </span>
                <span className="layer-elevation">
                  Y{layer.elements?.[0]?.elevation?.toFixed(1) ?? '0.0'}
                </span>
                <button
                  type="button"
                  className="layer-eye"
                  aria-label={hidden ? '显示图层' : '隐藏图层'}
                  onClick={(event) => {
                    event.stopPropagation();
                    onToggleLayer(layer.id);
                  }}
                >
                  {hidden ? <EyeInvisibleOutlined /> : <EyeOutlined />}
                </button>
              </div>
            );
          })
        )}
      </div>

      {selectedLayer && selectedStats && (
        <div className="layer-detail">
          <div className="layer-detail-head">
            <span className="layer-detail-title">
              <NodeIndexOutlined /> {selectedLayer.name}
            </span>
            <Tooltip title="在视口中定位该图层">
              <Button
                type="text"
                size="small"
                icon={<AimOutlined />}
                onClick={() => onFocusLayer(selectedLayer.id)}
              >
                定位
              </Button>
            </Tooltip>
          </div>
          <div className="layer-detail-stats">
            <span>
              ROLE <b>{roleLabel(selectedLayer.role)}</b>
            </span>
            <span>
              Y <b>{selectedStats.elevation.toFixed(2)}</b>
            </span>
            <span>
              DEPTH <b>{selectedStats.depth.toFixed(2)}</b>
            </span>
            <span>
              MATERIAL <b>{selectedLayer.material || 'painted'}</b>
            </span>
          </div>
          <div className="layer-detail-names">
            {selectedStats.names.map((name) => (
              <Tag key={name} bordered={false}>
                {name}
              </Tag>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
