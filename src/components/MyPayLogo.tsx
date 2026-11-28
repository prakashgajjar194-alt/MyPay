import React, { useState } from 'react';

interface MyPayLogoProps {
  size?: number; // size in px, default 40
  className?: string;
  showText?: boolean;
}

export const MyPayLogo: React.FC<MyPayLogoProps> = ({
  size = 40,
  className = '',
  showText = false,
}) => {
  const [imgError, setImgError] = useState(false);

  return (
    <div className={`inline-flex items-center gap-2 ${className}`}>
      {!imgError ? (
        <img
          src="Mypay_logo.png"
          alt="MyPay Logo"
          style={{ width: size, height: size }}
          className="rounded-full object-cover shrink-0 shadow-xs border border-white/20"
          onError={() => setImgError(true)}
        />
      ) : (
        /* Pixel-perfect vector recreation of the uploaded MyPay Logo */
        <svg
          width={size}
          height={size}
          viewBox="0 0 100 100"
          fill="none"
          xmlns="http://www.w3.org/2000/svg"
          className="rounded-full shadow-xs shrink-0 select-none"
        >
          {/* Outer circle gradient */}
          <circle cx="50" cy="50" r="48" fill="url(#outerGrad)" stroke="#0284c7" strokeWidth="2.5" />
          <circle cx="50" cy="50" r="44" fill="#ffffff" />

          {/* Speed horizontal lines on the left */}
          <path d="M18 30 H28" stroke="#0284c7" strokeWidth="3" strokeLinecap="round" />
          <path d="M14 38 H29" stroke="#0284c7" strokeWidth="3.5" strokeLinecap="round" />
          <path d="M18 46 H30" stroke="#0284c7" strokeWidth="3" strokeLinecap="round" />

          {/* Left leg of 'M' (deep royal blue) */}
          <path
            d="M32 60 L38 24 C38.5 21 41.5 19 44.5 20 C47.5 21 48 24 49 28 L57 52 L65 24 C66 20.5 69 19 72 20 C75 21.5 75.5 24.5 74.5 28 L68 60"
            stroke="url(#blueLegGrad)"
            strokeWidth="8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />

          {/* Right wing of 'M' in emerald green fold with Indian Rupee symbol */}
          <path
            d="M62 30 L73 24 C77 22 81 25 82 30 L85 58 C85.5 60 84 62 82 62 L66 62 C64 62 63 60 63.5 58 Z"
            fill="url(#greenFoldGrad)"
          />
          {/* ₹ Rupee symbol in white inside green fold */}
          <text
            x="74"
            y="48"
            fontSize="14"
            fontWeight="bold"
            fill="#ffffff"
            textAnchor="middle"
            fontFamily="Space Grotesk, sans-serif"
          >
            ₹
          </text>

          {/* Stylized MyPay brand text */}
          <text
            x="50"
            y="76"
            fontSize="17"
            fontWeight="800"
            fill="#0f172a"
            textAnchor="middle"
            fontFamily="Space Grotesk, sans-serif"
            letterSpacing="-0.5px"
          >
            My<tspan fill="#0284c7">Pay</tspan>
          </text>

          {/* Tricolor speed swoosh under text */}
          <path d="M42 82 L65 82" stroke="#ea580c" strokeWidth="2.2" strokeLinecap="round" />
          <path d="M38 85 L61 85" stroke="#16a34a" strokeWidth="2.2" strokeLinecap="round" />

          <defs>
            <linearGradient id="outerGrad" x1="10" y1="10" x2="90" y2="90" gradientUnits="userSpaceOnUse">
              <stop stopColor="#0284c7" />
              <stop offset="1" stopColor="#003566" />
            </linearGradient>
            <linearGradient id="blueLegGrad" x1="25" y1="20" x2="70" y2="60" gradientUnits="userSpaceOnUse">
              <stop stopColor="#0369a1" />
              <stop offset="0.6" stopColor="#0284c7" />
              <stop offset="1" stopColor="#38bdf8" />
            </linearGradient>
            <linearGradient id="greenFoldGrad" x1="60" y1="20" x2="85" y2="60" gradientUnits="userSpaceOnUse">
              <stop stopColor="#84cc16" />
              <stop offset="1" stopColor="#15803d" />
            </linearGradient>
          </defs>
        </svg>
      )}

      {showText && (
        <div className="flex flex-col leading-tight">
          <span className="font-bold text-sm font-headline-sm text-primary tracking-tight">
            My<span className="text-secondary">Pay</span>
          </span>
          <span className="text-[10px] text-on-surface-variant font-medium">Smart UPI & Inventory</span>
        </div>
      )}
    </div>
  );
};
