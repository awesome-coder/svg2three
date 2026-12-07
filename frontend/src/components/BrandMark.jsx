import React from 'react';

export function BrandMark({ size = 34 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 40 40" fill="none" aria-hidden="true">
      <path
        d="M20 2.5 35.2 11v18L20 37.5 4.8 29V11L20 2.5Z"
        fill="url(#brand-fill)"
        stroke="#68ebd7"
        strokeWidth="1.1"
      />
      <path d="M20 10 28.8 15v10L20 30l-8.8-5V15L20 10Z" fill="#0a151c" stroke="#68ebd7" strokeOpacity=".5" />
      <path d="M20 10v20M11.2 15l17.6 10M28.8 15 11.2 25" stroke="#4fd6c2" strokeOpacity=".45" strokeWidth=".8" />
      <circle cx="20" cy="20" r="3.2" fill="#e9b44c" />
      <defs>
        <linearGradient id="brand-fill" x1="8" y1="4" x2="34" y2="36" gradientUnits="userSpaceOnUse">
          <stop stopColor="#16303b" />
          <stop offset="1" stopColor="#0a1a22" />
        </linearGradient>
      </defs>
    </svg>
  );
}
