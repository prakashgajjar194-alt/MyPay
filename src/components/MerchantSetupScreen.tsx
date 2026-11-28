import React, { useState } from 'react';
import { MerchantConfig } from '../types';
import { STORE_TYPES, getStoreTypeFromCategory } from '../data/storeTypes';
import { useLanguage } from '../context/LanguageContext';

interface MerchantSetupScreenProps {
  config: MerchantConfig;
  onSaveConfig: (updated: Partial<MerchantConfig>) => void;
  onBack: () => void;
  onTestSoundbox: () => void;
}

export const MerchantSetupScreen: React.FC<MerchantSetupScreenProps> = ({
  config,
  onSaveConfig,
  onBack,
  onTestSoundbox,
}) => {
  const { currentLanguageDef, setIsLanguageModalOpen } = useLanguage();

  const [shopName, setShopName] = useState(config.shopName);
  const [ownerName, setOwnerName] = useState(config.ownerName);
  const [category, setCategory] = useState(config.category);
  const [storeType, setStoreType] = useState(() => {
    return config.storeType || getStoreTypeFromCategory(config.category).id;
  });
  const [upiId, setUpiId] = useState(config.upiId);
  const [soundboxEnabled, setSoundboxEnabled] = useState(config.soundboxEnabled);
  const [savedSuccess, setSavedSuccess] = useState(false);

  const selectedStoreDef = STORE_TYPES.find((s) => s.id === storeType) || STORE_TYPES[STORE_TYPES.length - 1];

  const handleStoreTypeChange = (newTypeId: string) => {
    setStoreType(newTypeId);
    const def = STORE_TYPES.find((s) => s.id === newTypeId);
    if (def) {
      setCategory(def.name);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    onSaveConfig({
      shopName,
      ownerName,
      category,
      storeType,
      upiId: upiId.toLowerCase().trim(),
      soundboxEnabled,
    });
    setSavedSuccess(true);
    setTimeout(() => {
      setSavedSuccess(false);
      onBack();
    }, 1200);
  };

  return (
    <div className="bg-background text-on-surface antialiased min-h-screen flex flex-col font-body-md select-none">
      {/* Top App Bar */}
      <header className="fixed top-0 left-0 w-full z-50 bg-surface-container-lowest border-b border-outline-variant shadow-xs">
        <div className="max-w-xl mx-auto h-14 px-4 flex justify-between items-center">
          <div className="flex items-center gap-2">
            <button
              onClick={onBack}
              aria-label="પાછા જાઓ"
              className="w-10 h-10 rounded-lg flex items-center justify-center text-on-surface hover:bg-surface-container active:scale-95 transition-all cursor-pointer"
              type="button"
            >
              <span className="material-symbols-outlined">arrow_back</span>
            </button>
            <div className="flex items-center gap-2">
              <span className="material-symbols-outlined text-primary text-2xl">storefront</span>
              <span className="text-headline-sm font-headline-sm font-bold text-primary tracking-tight">
                {shopName || 'દુકાન પ્રોફાઇલ'}
              </span>
            </div>
          </div>
          <div className="flex items-center gap-2">
            {/* 22 Indian Languages Button */}
            <button
              type="button"
              onClick={() => setIsLanguageModalOpen(true)}
              className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-surface-container text-primary hover:bg-surface-container-high text-label-md font-label-md border border-outline-variant cursor-pointer active:scale-95 transition-all"
              title="ભારતીય ૨૨ ભાષાઓ પસંદ કરો (22 Indian Languages)"
            >
              <span className="material-symbols-outlined text-[15px] text-secondary">translate</span>
              <span className="font-bold">{currentLanguageDef.name}</span>
            </button>

            <button
              onClick={onTestSoundbox}
              aria-label="ધ્વનિ સેટિંગ"
              className="w-10 h-10 rounded-lg flex items-center justify-center text-on-surface-variant hover:bg-surface-container active:scale-95 transition-all cursor-pointer"
              type="button"
            >
              <span className="material-symbols-outlined">volume_up</span>
            </button>
          </div>
        </div>
      </header>

      {/* Main Canvas */}
      <main className="flex-1 pt-14 pb-28 flex justify-center">
        <div className="w-full max-w-xl mx-auto px-4 py-2 space-y-4">
          {/* Progress Indicator Segment */}
          <section className="pt-3 space-y-2">
            <div className="flex items-center justify-between text-label-md font-label-md">
              <span className="text-secondary font-semibold flex items-center gap-1.5">
                <span className="material-symbols-outlined text-secondary text-sm material-symbols-fill">
                  check_circle
                </span>
                દુકાન નોંધણી અને સેટિંગ્સ (Store Registration & Profile)
              </span>
              <span className="text-on-surface-variant">Step 1 of 2</span>
            </div>
            <div className="w-full h-2 bg-surface-container rounded-full overflow-hidden">
              <div className="h-full bg-secondary w-full rounded-full transition-all duration-300"></div>
            </div>
          </section>

          {/* Merchant Header Showcase Bento Card */}
          <section className="bg-surface-container-lowest border border-outline-variant rounded-2xl p-4 shadow-xs relative overflow-hidden">
            <div className="flex items-start justify-between gap-4">
              <div>
                <span className="inline-block px-2.5 py-0.5 rounded-full bg-secondary-container text-on-secondary-container text-label-sm font-label-sm font-semibold mb-2">
                  MyPay Verified Merchant Profile
                </span>
                <h2 className="text-title-lg font-headline-sm font-bold text-primary">
                  {shopName || 'નવી દુકાન નોંધણી'}
                </h2>
                <p className="text-body-sm text-on-surface-variant mt-0.5">
                  પ્રોપરાઈટર: {ownerName || 'રાજેશભાઈ પટેલ'}
                </p>
                <div className="mt-2 flex items-center gap-2">
                  <span className="text-[11px] bg-primary/10 text-primary font-bold px-2 py-0.5 rounded-full">
                    {selectedStoreDef.name}
                  </span>
                  <span className="text-[11px] text-outline">
                    • {selectedStoreDef.categories.length - 1} કેટેગરીઝ
                  </span>
                </div>
              </div>
              <div className="w-12 h-12 rounded-2xl bg-secondary-container flex items-center justify-center text-on-secondary-container shrink-0">
                <span className="material-symbols-outlined text-2xl">{selectedStoreDef.icon}</span>
              </div>
            </div>

            <div className="mt-4 pt-3 border-t border-outline-variant/60 flex items-center justify-between text-label-sm text-on-surface-variant">
              <div className="flex items-center gap-1">
                <span className="material-symbols-outlined text-secondary text-base">verified_user</span>
                <span>NPCI / UPI 100% સુરક્ષિત</span>
              </div>
              <div className="flex items-center gap-1">
                <span className="material-symbols-outlined text-secondary text-base">bolt</span>
                <span>ત્વરિત જમા (Direct SBI IMPS)</span>
              </div>
            </div>
          </section>

          {/* Primary Registration Form */}
          <form className="space-y-3.5" onSubmit={handleSubmit}>
            {/* Field 1: Business Name */}
            <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-3.5 focus-within:border-secondary focus-within:ring-2 focus-within:ring-secondary/20 transition-all">
              <div className="flex justify-between items-center mb-1.5">
                <label
                  className="text-label-lg font-label-lg text-primary flex items-center gap-1.5 font-bold"
                  htmlFor="businessName"
                >
                  <span>દુકાનનું નામ (Business Name)</span>
                  <span className="text-error font-bold">*</span>
                </label>
                <span className="text-label-sm font-label-sm text-on-surface-variant">
                  બિલ &amp; QR પર દેખાશે
                </span>
              </div>
              <div className="relative flex items-center">
                <span className="material-symbols-outlined absolute left-3 text-outline text-xl pointer-events-none">
                  store
                </span>
                <input
                  className="w-full pl-10 pr-4 py-2.5 bg-surface-container-lowest rounded-lg border border-outline-variant font-body-lg text-body-lg text-on-surface focus:outline-none focus:border-secondary focus:ring-0 placeholder:text-outline"
                  id="businessName"
                  name="businessName"
                  value={shopName}
                  onChange={(e) => setShopName(e.target.value)}
                  placeholder="ઉદા. શ્રી ગણેશ ટ્રેડર્સ"
                  required
                  type="text"
                />
              </div>
            </div>

            {/* Field 2: Merchant / Owner Name */}
            <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-3.5 focus-within:border-secondary focus-within:ring-2 focus-within:ring-secondary/20 transition-all">
              <div className="flex justify-between items-center mb-1.5">
                <label
                  className="text-label-lg font-label-lg text-primary flex items-center gap-1.5 font-bold"
                  htmlFor="ownerName"
                >
                  <span>મર્ચન્ટ / માલિકનું નામ (Owner Name)</span>
                  <span className="text-error font-bold">*</span>
                </label>
                <span className="text-label-sm font-label-sm text-on-surface-variant">
                  KYC ખાતા મુજબ
                </span>
              </div>
              <div className="relative flex items-center">
                <span className="material-symbols-outlined absolute left-3 text-outline text-xl pointer-events-none">
                  badge
                </span>
                <input
                  className="w-full pl-10 pr-4 py-2.5 bg-surface-container-lowest rounded-lg border border-outline-variant font-body-lg text-body-lg text-on-surface focus:outline-none focus:border-secondary focus:ring-0 placeholder:text-outline"
                  id="ownerName"
                  name="ownerName"
                  value={ownerName}
                  onChange={(e) => setOwnerName(e.target.value)}
                  placeholder="નામ લખો"
                  required
                  type="text"
                />
              </div>
            </div>

            {/* Field 3: STORE TYPE REGISTRATION DROPDOWN (All 18 Store Types) */}
            <div className="bg-surface-container-lowest border-2 border-primary/30 rounded-xl p-3.5 focus-within:border-secondary focus-within:ring-2 focus-within:ring-secondary/20 transition-all shadow-xs">
              <div className="flex items-center justify-between mb-1.5">
                <label
                  className="block text-label-lg font-label-lg text-primary font-bold"
                  htmlFor="businessCategory"
                >
                  દુકાનનો વ્યવસાય પ્રકાર (Store Registration Category) <span className="text-error font-bold">*</span>
                </label>
                <span className="text-[10px] bg-secondary-container text-secondary font-bold px-2 py-0.5 rounded-full">
                  ૧૮ સ્ટોર પ્રકારો ઉપલબ્ધ
                </span>
              </div>

              <div className="relative flex items-center">
                <span className="material-symbols-outlined absolute left-3 text-secondary text-xl pointer-events-none">
                  {selectedStoreDef.icon}
                </span>
                <select
                  className="w-full pl-10 pr-10 py-2.5 bg-surface-container-lowest rounded-lg border border-outline-variant font-body-md text-body-md text-on-surface appearance-none focus:outline-none focus:border-secondary focus:ring-0 cursor-pointer font-bold"
                  id="businessCategory"
                  name="businessCategory"
                  value={storeType}
                  onChange={(e) => handleStoreTypeChange(e.target.value)}
                >
                  {STORE_TYPES.map((st) => (
                    <option key={st.id} value={st.id}>
                      {st.name}
                    </option>
                  ))}
                </select>
                <span className="material-symbols-outlined absolute right-3 text-outline pointer-events-none text-xl">
                  expand_more
                </span>
              </div>

              {/* Dynamic Helper for Selected Store Type */}
              <div className="mt-2.5 p-2 bg-surface-container-low rounded-lg border border-outline-variant/50 text-[11px] text-on-surface-variant space-y-1">
                <p>
                  🏷️ <strong>આ સ્ટોર મુજબ સેટ થતી કેટેગરીઝ:</strong> {selectedStoreDef.categories.filter((c) => c !== 'બધા (All)').slice(0, 4).join(', ')}...
                </p>
                <p>
                  📏 <strong>આ સ્ટોરના માપનના એકમો:</strong> {selectedStoreDef.units.map((u) => u.value.split(' ')[0]).join(', ')}
                </p>
              </div>
            </div>

            {/* Field 4: CRITICAL UPI ID / VPA Entry Container */}
            <div className="bg-surface-container-lowest border-2 border-secondary/40 rounded-xl p-3.5 relative overflow-hidden shadow-xs">
              <div className="absolute top-0 left-0 right-0 h-1 bg-secondary"></div>
              <div className="flex items-center justify-between mb-1.5">
                <div className="flex items-center gap-1.5">
                  <span className="material-symbols-outlined text-secondary text-xl material-symbols-fill">
                    account_balance
                  </span>
                  <label className="text-label-lg font-label-lg text-primary font-bold" htmlFor="upiId">
                    ખાસ મહત્વનું UPI ID / VPA
                  </label>
                </div>
                <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-secondary-container text-on-secondary-container text-label-sm font-label-sm font-semibold">
                  <span className="material-symbols-outlined text-xs material-symbols-fill">verified</span>
                  લાઇવ કલેક્શન VPA
                </span>
              </div>

              <div className="relative flex items-center">
                <span className="material-symbols-outlined absolute left-3 text-outline text-xl pointer-events-none">
                  alternate_email
                </span>
                <input
                  className="w-full pl-10 pr-4 py-2.5 bg-surface-container-lowest rounded-lg border border-outline-variant font-mono font-bold text-body-lg text-primary focus:outline-none focus:border-secondary focus:ring-0 placeholder:text-outline lowercase"
                  id="upiId"
                  name="upiId"
                  value={upiId}
                  onChange={(e) => setUpiId(e.target.value.toLowerCase().trim())}
                  placeholder="તમારું UPI ID લખો (દા.ત. shop@okaxis, 9876543210@paytm)"
                  required
                  type="text"
                />
              </div>
              <p className="text-[11px] text-on-surface-variant mt-1.5 leading-snug">
                ⚠️ કસ્ટમર જ્યારે કાઉન્ટર પર QR સ્કેન કરશે ત્યારે નાણાં સીધા આ જ UPI ID ના બેંક ખાતામાં જશે.
              </p>
            </div>

            {/* Field 5: Soundbox Audio Switch */}
            <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-3.5 flex items-center justify-between shadow-2xs">
              <div className="flex items-center gap-2.5">
                <div
                  className={`w-9 h-9 rounded-xl flex items-center justify-center ${
                    soundboxEnabled ? 'bg-secondary text-white' : 'bg-surface-container text-outline'
                  }`}
                >
                  <span className="material-symbols-outlined text-xl">
                    {soundboxEnabled ? 'volume_up' : 'volume_off'}
                  </span>
                </div>
                <div>
                  <h4 className="font-bold text-xs text-primary font-headline-sm">ઓડિયો સાઉન્ડબોક્સ ઘોષણા</h4>
                  <p className="text-[11px] text-on-surface-variant">પેમેન્ટ આવતાં જ સ્પીકરમાં અવાજ બોલશે</p>
                </div>
              </div>

              <button
                type="button"
                onClick={() => setSoundboxEnabled(!soundboxEnabled)}
                className={`w-12 h-6 rounded-full transition-colors relative cursor-pointer ${
                  soundboxEnabled ? 'bg-secondary' : 'bg-outline-variant'
                }`}
              >
                <div
                  className={`w-5 h-5 rounded-full bg-white absolute top-0.5 transition-transform ${
                    soundboxEnabled ? 'left-6.5' : 'left-0.5'
                  }`}
                ></div>
              </button>
            </div>

            {/* Field 6: 22 Indian Languages Settings Card */}
            <div className="bg-surface-container-lowest border border-outline-variant rounded-xl p-3.5 flex items-center justify-between shadow-2xs">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-primary text-white flex items-center justify-center font-bold">
                  <span className="material-symbols-outlined text-xl">translate</span>
                </div>
                <div>
                  <h4 className="font-bold text-xs text-primary font-headline-sm">એપ ભાષા (22 Languages)</h4>
                  <p className="text-[11px] text-on-surface-variant">
                    હાલની ભાષા: <strong>{currentLanguageDef.name} ({currentLanguageDef.nameEn})</strong>
                  </p>
                </div>
              </div>

              <button
                type="button"
                onClick={() => setIsLanguageModalOpen(true)}
                className="px-3 py-1.5 bg-primary/10 text-primary border border-primary/20 hover:bg-primary/20 font-bold rounded-xl text-xs active:scale-95 transition-all cursor-pointer"
              >
                બદલો
              </button>
            </div>

            {/* Save CTA */}
            {savedSuccess && (
              <div className="p-3 bg-secondary-container text-secondary text-xs font-bold rounded-xl flex items-center gap-2 animate-in fade-in">
                <span className="material-symbols-outlined text-base">check_circle</span>
                <span>દુકાન પ્રોફાઇલ અને સ્ટોર સેટિંગ્સ સફળતાપૂર્વક સાચવ્યાં!</span>
              </div>
            )}

            <button
              type="submit"
              className="w-full py-3.5 bg-secondary text-white font-bold rounded-xl shadow-xs hover:bg-secondary/90 active:scale-95 transition-all text-xs flex items-center justify-center gap-1.5 cursor-pointer"
            >
              <span className="material-symbols-outlined text-base">save</span>
              <span>પ્રોફાઇલ સાચવો (Save Store Registration)</span>
            </button>
          </form>
        </div>
      </main>
    </div>
  );
};
