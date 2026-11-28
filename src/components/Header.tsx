import React from 'react';
import { MyPayLogo } from './MyPayLogo';
import { useLanguage } from '../context/LanguageContext';

interface HeaderProps {
  shopName: string;
  categoryLabel?: string;
  soundboxEnabled: boolean;
  onToggleSoundbox: () => void;
  onBack?: () => void;
  title?: string;
  subtitle?: string;
  rightBadge?: React.ReactNode;
  adminTrigger?: React.ReactNode;
  onLogoClick?: () => void;
}

export const Header: React.FC<HeaderProps> = ({
  shopName,
  categoryLabel = 'UPI Merchant',
  soundboxEnabled,
  onToggleSoundbox,
  onBack,
  title,
  subtitle,
  rightBadge,
  adminTrigger,
  onLogoClick,
}) => {
  const { currentLanguageDef, setIsLanguageModalOpen } = useLanguage();

  return (
    <header className="fixed top-0 left-0 w-full z-50 bg-surface-container-lowest border-b border-outline-variant shadow-xs">
      <div className="max-w-md md:max-w-xl mx-auto h-14 px-3 md:px-4 flex items-center justify-between">
        {onBack ? (
          <div className="flex items-center gap-2">
            <button
              onClick={onBack}
              aria-label="પાછા જાઓ"
              className="w-9 h-9 -ml-1 flex items-center justify-center rounded-full text-primary hover:bg-surface-container active:scale-95 transition-all cursor-pointer"
            >
              <span className="material-symbols-outlined text-[24px]">arrow_back</span>
            </button>
            <div className="flex flex-col">
              <h1 className="font-headline-sm text-headline-sm text-primary leading-tight font-bold">
                {title || shopName}
              </h1>
              <span className="text-[11px] text-on-surface-variant flex items-center gap-1 font-label-sm">
                <span className="material-symbols-outlined text-[13px] text-secondary">storefront</span>
                {subtitle || shopName}
              </span>
            </div>
          </div>
        ) : (
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={onLogoClick}
              className="cursor-pointer active:scale-90 transition-transform p-0.5 rounded-xl hover:bg-surface-container/50"
              title={onLogoClick ? "એડમિન લૉગિન માટે ક્લિક કરો (Admin Login)" : "MyPay"}
            >
              <MyPayLogo size={36} />
            </button>
            <div className="flex flex-col">
              <div className="flex items-center gap-1.5">
                <h1 className="text-headline-sm font-headline-sm font-bold text-primary tracking-tight">
                  {shopName}
                </h1>
                <span
                  className="material-symbols-outlined text-secondary text-[18px] material-symbols-fill"
                  title="MyPay Verified UPI Merchant"
                >
                  verified
                </span>
              </div>
              <span className="text-[11px] leading-tight text-on-surface-variant font-label-sm line-clamp-1">
                MyPay • {categoryLabel}
              </span>
            </div>
          </div>
        )}

        {/* Right side items */}
        <div className="flex items-center gap-1.5 sm:gap-2">
          {adminTrigger}
          {rightBadge}

          {/* 22 Indian Language Switcher Pill */}
          <button
            type="button"
            onClick={() => setIsLanguageModalOpen(true)}
            className="flex items-center gap-1 px-2.5 py-1 rounded-full bg-surface-container hover:bg-surface-container-high border border-outline-variant text-primary text-xs font-bold transition-all active:scale-95 cursor-pointer shadow-2xs"
            title="૨૨ ભારતીય ભાષાઓ પસંદ કરો (22 Indian Languages)"
          >
            <span className="material-symbols-outlined text-[15px] text-secondary">translate</span>
            <span className="text-[11px]">{currentLanguageDef.name}</span>
          </button>

          {/* Soundbox Speaker Toggle */}
          <button
            onClick={onToggleSoundbox}
            title={soundboxEnabled ? 'સાઉન્ડબોક્સ ચાલુ છે' : 'સાઉન્ડબોક્સ બંધ છે'}
            className={`flex items-center gap-1.5 px-2 py-1 rounded-full border transition-all active:scale-95 cursor-pointer ${
              soundboxEnabled
                ? 'bg-surface-container border-outline-variant text-primary hover:bg-surface-container-high'
                : 'bg-surface-container-low border-outline-variant/60 text-outline'
            }`}
          >
            {soundboxEnabled && (
              <span className="relative flex h-2 w-2">
                <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-secondary-fixed-dim opacity-75"></span>
                <span className="relative inline-flex rounded-full h-2 w-2 bg-secondary"></span>
              </span>
            )}
            <span
              className={`material-symbols-outlined text-[18px] ${
                soundboxEnabled ? 'text-secondary material-symbols-fill' : 'text-outline'
              }`}
            >
              {soundboxEnabled ? 'volume_up' : 'volume_off'}
            </span>
          </button>
        </div>
      </div>
    </header>
  );
};
