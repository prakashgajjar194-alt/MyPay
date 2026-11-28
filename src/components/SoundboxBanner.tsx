import React from 'react';

interface SoundboxBannerProps {
  visible: boolean;
  title?: string;
  message?: string;
  onDismiss: () => void;
}

export const SoundboxBanner: React.FC<SoundboxBannerProps> = ({
  visible,
  title = 'સાઉન્ડબોક્સ ઓડિયો અનાઉન્સમેન્ટ',
  message = '"શ્રી ગણેશ પ્રોવિઝન: પેમેન્ટ સફળતાપૂર્વક મળ્યું!"',
  onDismiss,
}) => {
  if (!visible) return null;

  return (
    <div className="fixed bottom-16 left-1/2 -translate-x-1/2 w-[calc(100%-2rem)] max-w-sm bg-primary text-surface-container-lowest p-3 rounded-2xl shadow-2xl border border-secondary-fixed flex items-center justify-between z-50 transition-all duration-300 animate-in fade-in slide-in-from-bottom-6">
      <div className="flex items-center gap-3">
        <div className="w-9 h-9 rounded-xl bg-secondary text-on-secondary flex items-center justify-center animate-pulse shrink-0">
          <span className="material-symbols-outlined text-[20px]">volume_up</span>
        </div>
        <div className="min-w-0">
          <p className="font-headline-sm text-secondary-fixed text-xs font-semibold">{title}</p>
          <p className="font-body-sm text-surface-bright text-xs truncate">{message}</p>
        </div>
      </div>
      <button
        onClick={onDismiss}
        className="text-surface-dim hover:text-white p-1 rounded-full hover:bg-white/10 ml-2"
        aria-label="Dismiss banner"
      >
        <span className="material-symbols-outlined text-[18px]">close</span>
      </button>
    </div>
  );
};
