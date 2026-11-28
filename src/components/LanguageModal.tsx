import React, { useState } from 'react';
import { useLanguage } from '../context/LanguageContext';
import { LanguageCode } from '../i18n/languages';

export const LanguageModal: React.FC = () => {
  const { language, setLanguage, isLanguageModalOpen, setIsLanguageModalOpen, allLanguages } =
    useLanguage();
  const [search, setSearch] = useState('');

  if (!isLanguageModalOpen) return null;

  const filtered = allLanguages.filter(
    (l) =>
      l.name.toLowerCase().includes(search.toLowerCase()) ||
      l.nameEn.toLowerCase().includes(search.toLowerCase()) ||
      l.region.toLowerCase().includes(search.toLowerCase())
  );

  const handleSelect = (code: LanguageCode) => {
    setLanguage(code);
    setIsLanguageModalOpen(false);
  };

  return (
    <div className="fixed inset-0 z-50 bg-primary/80 backdrop-blur-xs flex items-center justify-center p-3 md:p-4 select-none">
      <div className="w-full max-w-lg bg-surface-container-lowest rounded-3xl shadow-2xl border-2 border-primary overflow-hidden flex flex-col max-h-[85vh] animate-in zoom-in-95">
        {/* Modal Header */}
        <div className="bg-primary text-white p-4 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-secondary flex items-center justify-center font-bold text-white shadow-xs">
              <span className="material-symbols-outlined text-[20px]">translate</span>
            </div>
            <div>
              <h3 className="font-bold text-base font-headline-sm">
                ભારતીય ૨૨ ભાષાઓ (22 Indian Languages)
              </h3>
              <p className="text-[11px] text-white/80">
                બંધારણની ૮મી અનુસૂચિ માન્ય તમામ ૨૨ ભાષાઓ
              </p>
            </div>
          </div>

          <button
            onClick={() => setIsLanguageModalOpen(false)}
            className="w-8 h-8 rounded-full bg-white/10 hover:bg-white/20 flex items-center justify-center text-white cursor-pointer"
          >
            ✕
          </button>
        </div>

        {/* Search Toolbar */}
        <div className="p-3 bg-surface-container-low border-b border-outline-variant/60 shrink-0">
          <div className="relative">
            <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
              search
            </span>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="ભાષા અથવા રાજ્ય શોધો (દા.ત. ગુજરાતી, Hindi, Marathi, Tamil)..."
              className="w-full pl-9 pr-3 py-2 text-xs bg-surface-container-lowest border border-outline-variant rounded-xl focus:border-secondary focus:outline-none"
            />
          </div>
        </div>

        {/* 22 Languages Grid */}
        <div className="p-3 overflow-y-auto flex-1 grid grid-cols-2 sm:grid-cols-3 gap-2">
          {filtered.map((lang) => {
            const isSelected = language === lang.code;

            return (
              <button
                key={lang.code}
                onClick={() => handleSelect(lang.code)}
                type="button"
                className={`p-3 rounded-2xl border-2 text-left transition-all cursor-pointer relative flex flex-col justify-between ${
                  isSelected
                    ? 'border-secondary bg-secondary-container/40 ring-2 ring-secondary/50 shadow-xs'
                    : 'border-outline-variant/70 bg-surface-container-lowest hover:border-secondary/60 hover:bg-surface-container-low'
                }`}
              >
                <div>
                  <div className="flex items-center justify-between gap-1">
                    <span className="text-base font-bold text-primary font-headline-sm block">
                      {lang.name}
                    </span>
                    {isSelected && (
                      <span className="w-5 h-5 rounded-full bg-secondary text-white text-[12px] flex items-center justify-center font-bold shrink-0">
                        ✓
                      </span>
                    )}
                  </div>
                  <span className="text-[11px] text-on-surface-variant font-medium block mt-0.5">
                    {lang.nameEn}
                  </span>
                </div>

                <span className="text-[10px] bg-surface-container text-outline px-2 py-0.5 rounded-full mt-2 inline-block self-start font-medium border border-outline-variant/40">
                  {lang.region}
                </span>
              </button>
            );
          })}
        </div>

        {/* Footer */}
        <div className="p-3 bg-surface-container-low border-t border-outline-variant/60 flex items-center justify-between text-xs text-on-surface-variant shrink-0">
          <span>
            હાલની ભાષા: <strong>{allLanguages.find((l) => l.code === language)?.name}</strong>
          </span>
          <button
            onClick={() => setIsLanguageModalOpen(false)}
            className="px-4 py-1.5 bg-primary text-white font-bold rounded-xl text-xs active:scale-95 cursor-pointer"
          >
            પૂર્ણ
          </button>
        </div>
      </div>
    </div>
  );
};
