import React, { useMemo, useRef } from 'react';
import { Button, Tooltip, Upload } from 'antd';
import {
  CodeOutlined,
  ReloadOutlined,
  ThunderboltFilled,
  UploadOutlined,
} from '@ant-design/icons';

export default function SourceEditor({
  svg,
  code,
  dirty,
  loading,
  onChange,
  onCompile,
  onReset,
  onUpload,
}) {
  const gutterRef = useRef(null);
  const lineCount = useMemo(() => Math.max(12, svg.split('\n').length), [svg]);

  return (
    <section className="panel source-panel">
      <div className="panel-heading">
        <div className="panel-heading-label">
          <span className="panel-index">02</span>
          <span>SVG 源文件</span>
          <span className={`compile-dot${dirty ? ' is-dirty' : ''}`} />
        </div>
        <div className="panel-actions">
          <Upload
            accept=".svg,image/svg+xml"
            showUploadList={false}
            beforeUpload={(file) => {
              const reader = new FileReader();
              reader.onload = () => onUpload?.(String(reader.result || ''), file.name);
              reader.readAsText(file);
              return false;
            }}
          >
            <Tooltip title="导入本地 SVG">
              <Button type="text" size="small" icon={<UploadOutlined />} />
            </Tooltip>
          </Upload>
          <Tooltip title="重新载入当前样本">
            <Button type="text" size="small" icon={<ReloadOutlined />} onClick={onReset} />
          </Tooltip>
        </div>
      </div>

      <div className="code-head">
        <span className="code-file">
          <CodeOutlined /> {code || 'custom-scene.svg'}
        </span>
        <span className="code-chars">{svg.length.toLocaleString('en-US')} chars</span>
      </div>

      <div className="code-editor">
        <div className="code-gutter" aria-hidden="true" ref={gutterRef}>
          {Array.from({ length: lineCount }).map((_, index) => (
            <span key={index}>{String(index + 1).padStart(2, '0')}</span>
          ))}
        </div>
        <textarea
          className="code-textarea"
          value={svg}
          spellCheck={false}
          wrap="off"
          onChange={(event) => onChange(event.target.value)}
          onScroll={(event) => {
            if (gutterRef.current) gutterRef.current.scrollTop = event.target.scrollTop;
          }}
          onKeyDown={(event) => {
            if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
              event.preventDefault();
              onCompile();
            }
          }}
          aria-label="SVG 源码"
        />
      </div>

      <div className="source-footer">
        <div className="source-note">
          <span className={`dirty-badge${dirty ? ' is-dirty' : ''}`}>
            {dirty ? 'MODIFIED' : 'SYNCED'}
          </span>
          <span>Ctrl + Enter 编译 · 支持 path / text</span>
        </div>
        <Button
          type="primary"
          className="compile-button"
          icon={<ThunderboltFilled />}
          loading={loading}
          disabled={!svg.trim()}
          onClick={onCompile}
        >
          编译为 3D
        </Button>
      </div>
    </section>
  );
}
