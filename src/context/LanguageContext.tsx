import React, { createContext, useContext, useState, useEffect } from 'react';
import {
  LanguageCode,
  LanguageDef,
  TranslationDictionary,
  INDIAN_22_LANGUAGES,
  getLanguageDef,
  getTranslation,
} from '../i18n/languages';

const STORAGE_KEY_LANG = 'mypay_app_language_v1';

interface LanguageContextType {
  language: LanguageCode;
  setLanguage: (code: LanguageCode) => void;
  currentLanguageDef: LanguageDef;
  t: (key: keyof TranslationDictionary) => string;
  isLanguageModalOpen: boolean;
  setIsLanguageModalOpen: (open: boolean) => void;
  allLanguages: LanguageDef[];
}

const LanguageContext = createContext<LanguageContextType | undefined>(undefined);

export const LanguageProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [language, setLanguageState] = useState<LanguageCode>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY_LANG);
      if (saved && INDIAN_22_LANGUAGES.some((l) => l.code === saved)) {
        return saved as LanguageCode;
      }
      return 'gu'; // Default Gujarati
    } catch {
      return 'gu';
    }
  });

  const [isLanguageModalOpen, setIsLanguageModalOpen] = useState(false);

  const setLanguage = (code: LanguageCode) => {
    setLanguageState(code);
    try {
      localStorage.setItem(STORAGE_KEY_LANG, code);
    } catch {}
  };

  const currentLanguageDef = getLanguageDef(language);

  const t = (key: keyof TranslationDictionary): string => {
    return getTranslation(language, key);
  };

  return (
    <LanguageContext.Provider
      value={{
        language,
        setLanguage,
        currentLanguageDef,
        t,
        isLanguageModalOpen,
        setIsLanguageModalOpen,
        allLanguages: INDIAN_22_LANGUAGES,
      }}
    >
      {children}
    </LanguageContext.Provider>
  );
};

export const useLanguage = () => {
  const context = useContext(LanguageContext);
  if (!context) {
    throw new Error('useLanguage must be used within a LanguageProvider');
  }
  return context;
};
