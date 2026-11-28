import React, { useState, useEffect } from 'react';
import confetti from 'canvas-confetti';
import { QRCodeDisplay } from './QRCodeDisplay';
import { MerchantConfig } from '../types';
import { MyPayLogo } from './MyPayLogo';

interface CustomerQRScreenProps {
  amount: number;
  config: MerchantConfig;
  onBack: () => void;
  onPaymentConfirmed: (amount: number, customerName: string) => void;
  onTestSoundbox: () => void;
}

export const CustomerQRScreen: React.FC<CustomerQRScreenProps> = ({
  amount,
  config,
  onBack,
  onPaymentConfirmed,
  onTestSoundbox,
}) => {
  const [secondsLeft, setSecondsLeft] = useState<number>(282); // 4m 42s
  const [showSuccessModal, setShowSuccessModal] = useState<boolean>(false);
  const [copiedVpa, setCopiedVpa] = useState<boolean>(false);
  const [generatedRef] = useState<string>(() =>
    Math.floor(100000000000 + Math.random() * 900000000000).toString()
  );

  useEffect(() => {
    const timer = setInterval(() => {
      setSecondsLeft((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  const formatTimer = (sec: number) => {
    const mins = Math.floor(sec / 60);
    const secs = sec % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  };

  const handleCopyVpa = () => {
    navigator.clipboard?.writeText(config.upiId).catch(() => {});
    setCopiedVpa(true);
    setTimeout(() => setCopiedVpa(false), 2000);
  };

  const handlePaymentSuccess = () => {
    // Fire celebratory confetti!
    try {
      confetti({
        particleCount: 80,
        spread: 70,
        origin: { y: 0.6 },
        colors: ['#006d43', '#75f8b3', '#000f1d', '#d97706'],
      });
    } catch {
      // Ignore if unavailable
    }

    setShowSuccessModal(true);
    onPaymentConfirmed(amount, 'કસ્ટમર QR પેમેન્ટ');
  };

  return (
    <div className="bg-background text-on-surface antialiased min-h-screen flex flex-col font-body-md select-none">
      {/* TOP APP BAR (Dedicated Transaction Flow Header) */}
      <header className="fixed top-0 left-0 w-full z-50 bg-surface-container-lowest border-b border-outline-variant/60 shadow-xs">
        <div className="max-w-lg mx-auto h-14 px-4 flex items-center justify-between">
          <div className="flex items-center space-x-2.5">
            <button
              onClick={onBack}
              aria-label="પાછા જાઓ"
              className="w-10 h-10 -ml-1.5 flex items-center justify-center rounded-full text-primary hover:bg-surface-container active:scale-95 transition-all"
            >
              <span className="material-symbols-outlined text-[24px]">arrow_back</span>
            </button>
            <div className="flex items-center gap-2">
              <MyPayLogo size={32} />
              <div className="flex flex-col">
                <h1 className="font-headline-sm text-headline-sm text-primary leading-tight font-bold">
                  કસ્ટમર પેમેન્ટ QR
                </h1>
                <span className="font-label-sm text-label-sm text-on-surface-variant flex items-center gap-1 font-medium">
                  <span className="material-symbols-outlined text-[13px] text-secondary">storefront</span>
                  {config.shopName}
                </span>
              </div>
            </div>
          </div>

          {/* Live Voice Soundbox Sync Indicator */}
          <div className="flex items-center gap-2">
            <div className="flex items-center gap-1.5 bg-secondary-container/40 px-2.5 py-1 rounded-full border border-secondary/30">
              <span className="w-2 h-2 rounded-full bg-secondary animate-pulse"></span>
              <span className="font-label-sm text-label-sm text-on-secondary-container font-semibold">
                સાઉન્ડબોક્સ કનેક્ટેડ
              </span>
            </div>
            <button
              onClick={onTestSoundbox}
              aria-label="વોલ્યુમ ચકાસો"
              title="સાઉન્ડબોક્સ ઓડિયો ટેસ્ટ"
              className="w-9 h-9 flex items-center justify-center rounded-full text-primary hover:bg-surface-container active:scale-95 transition-all"
            >
              <span className="material-symbols-outlined text-[22px] material-symbols-fill text-secondary">
                volume_up
              </span>
            </button>
          </div>
        </div>
      </header>

      {/* MAIN VIEWPORT CONTAINER */}
      <main className="flex-1 w-full max-w-md mx-auto pt-16 pb-8 px-4 flex flex-col items-center justify-between">
        {/* Sub-status Bar: Scanning Callout */}
        <div className="w-full flex justify-center mt-2 mb-2">
          <div className="inline-flex items-center gap-2 bg-surface-container-lowest border border-outline-variant/80 px-3.5 py-1.5 rounded-full shadow-xs">
            <span className="relative flex h-2.5 w-2.5">
              <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-secondary opacity-75"></span>
              <span className="relative inline-flex rounded-full h-2.5 w-2.5 bg-secondary"></span>
            </span>
            <span className="font-label-md text-label-md text-on-surface font-semibold tracking-wide">
              લાઈવ પેમેન્ટ માટે સ્કેન કરો
            </span>
            <span className="text-outline-variant font-body-sm text-[11px]">•</span>
            <span className="font-label-sm text-label-sm text-on-surface-variant font-medium">Live UPI</span>
          </div>
        </div>

        {/* PRIMARY DYNAMIC QR BILL CARD */}
        <div className="w-full bg-surface-container-lowest rounded-2xl border border-outline-variant/90 shadow-md relative overflow-hidden transition-all mt-1">
          {/* Top Trust Accent Navy Border Strip */}
          <div className="h-1.5 w-full bg-primary-container"></div>

          {/* Merchant Context & Amount Header */}
          <div className="pt-4 pb-3 px-6 text-center border-b border-surface-container-high/70 bg-gradient-to-b from-surface-container-low/40 to-transparent">
            <p className="font-label-md text-label-md text-on-surface-variant mb-0.5 font-medium">
              કુલ ચૂકવવાપાત્ર રકમ (Total Bill Amount)
            </p>
            <div className="flex items-center justify-center gap-1.5 text-primary">
              <span className="font-display-currency text-2xl font-bold text-on-surface-variant">₹</span>
              <span className="font-display-currency text-4xl tracking-tight font-bold">
                {amount.toLocaleString('en-IN')}
              </span>
            </div>
            <p className="font-body-sm text-body-sm text-secondary font-semibold mt-0.5">
              ₹ {amount.toLocaleString('en-IN')} ચૂકવો{' '}
              <span className="text-on-surface-variant font-normal">
                (Pay to {config.shopName})
              </span>
            </p>
          </div>

          {/* Centered QR Presentation Area */}
          <div className="p-5 flex flex-col items-center justify-center bg-surface-container-lowest">
            {/* Scannable Frame with corner guides */}
            <div className="relative p-3.5 bg-surface-container-lowest rounded-xl border border-outline-variant/60 shadow-xs flex items-center justify-center">
              {/* Outer QR Boundary Corners */}
              <div className="absolute -top-1 -left-1 w-4 h-4 border-t-2 border-l-2 border-primary rounded-tl-sm"></div>
              <div className="absolute -top-1 -right-1 w-4 h-4 border-t-2 border-r-2 border-primary rounded-tr-sm"></div>
              <div className="absolute -bottom-1 -left-1 w-4 h-4 border-b-2 border-l-2 border-primary rounded-bl-sm"></div>
              <div className="absolute -bottom-1 -right-1 w-4 h-4 border-b-2 border-r-2 border-primary rounded-br-sm"></div>

              {/* Dynamic QR canvas */}
              <QRCodeDisplay
                upiId={config.upiId}
                payeeName={config.shopName}
                amount={amount}
                size={218}
              />
            </div>

            {/* Verified Merchant VPA Pill with Copy Interaction */}
            <div className="mt-3.5 flex items-center gap-1.5 bg-surface-container-low px-3.5 py-1.5 rounded-full border border-outline-variant/70">
              <span className="material-symbols-outlined text-[16px] text-secondary material-symbols-fill">
                verified
              </span>
              <span className="font-mono text-body-sm font-semibold text-primary tracking-tight">
                {config.upiId}
              </span>
              <button
                type="button"
                className="ml-1 text-on-surface-variant hover:text-primary active:scale-90 transition-transform p-0.5"
                onClick={handleCopyVpa}
                title="કૉપિ કરો"
              >
                <span className="material-symbols-outlined text-[16px]">
                  {copiedVpa ? 'check' : 'content_copy'}
                </span>
              </button>
            </div>
            {copiedVpa && (
              <span className="text-[10px] text-secondary font-semibold mt-1">
                UPI ID કૉપિ થઈ ગઈ છે!
              </span>
            )}

            {/* Session Timeout Bar */}
            <div className="mt-2.5 flex items-center gap-1.5 text-on-surface-variant font-label-sm text-label-sm">
              <span className="material-symbols-outlined text-[15px] text-tertiary-container">
                schedule
              </span>
              <span>
                આ QR કોડ માન્ય છે:{' '}
                <strong className="text-primary font-headline-sm text-label-sm">
                  {formatTimer(secondsLeft)}
                </strong>
              </span>
            </div>
          </div>

          {/* Supported App Partners Badges */}
          <div className="px-5 py-2.5 bg-surface-container-low/70 border-t border-outline-variant/40 flex items-center justify-between text-on-surface-variant">
            <span className="font-label-sm text-label-sm font-medium">સ્વીકાર્ય (Accepted):</span>
            <div className="flex items-center gap-2 font-headline-sm text-[11px] font-bold text-on-surface">
              <span className="px-1.5 py-0.5 bg-surface-container-lowest rounded border border-outline-variant/60 shadow-2xs">
                GPay
              </span>
              <span className="px-1.5 py-0.5 bg-surface-container-lowest rounded border border-outline-variant/60 shadow-2xs">
                PhonePe
              </span>
              <span className="px-1.5 py-0.5 bg-surface-container-lowest rounded border border-outline-variant/60 shadow-2xs">
                Paytm
              </span>
              <span className="px-1.5 py-0.5 bg-surface-container-lowest rounded border border-outline-variant/60 shadow-2xs">
                BHIM
              </span>
            </div>
          </div>
        </div>

        {/* SOUNDBOX CONFIRMATION AUDIT CALLOUT */}
        <div className="w-full mt-3 p-3 bg-surface-container-lowest rounded-xl border border-secondary/30 flex items-center justify-between shadow-xs">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-lg bg-secondary-container/40 flex items-center justify-center text-on-secondary-container shrink-0">
              <span className="material-symbols-outlined text-[20px] material-symbols-fill text-secondary">
                campaign
              </span>
            </div>
            <div className="flex flex-col">
              <p className="font-headline-sm text-[13px] text-primary leading-tight font-bold">
                સ્વચાલિત ઑડિયો પુષ્ટિ
              </p>
              <p className="font-body-sm text-[11px] text-on-surface-variant leading-tight">
                પેમેન્ટ આવતા જ સ્પીકર પર બોલશે
              </p>
            </div>
          </div>
          <div className="flex items-center gap-1 text-secondary font-headline-sm text-label-sm font-bold">
            <span className="material-symbols-outlined text-[18px]">graphic_eq</span>
            <span>સક્રિય</span>
          </div>
        </div>

        {/* BOTTOM ACTION CTAs */}
        <section className="w-full mt-4 flex flex-col gap-2.5">
          {/* Primary Green Action: Payment Received */}
          <button
            type="button"
            className="w-full h-14 bg-secondary text-on-secondary rounded-xl font-label-lg text-label-lg flex items-center justify-center gap-2 shadow-md border-b-2 border-on-secondary-container active:scale-[0.98] transition-all cursor-pointer font-bold"
            onClick={handlePaymentSuccess}
          >
            <span className="material-symbols-outlined text-[24px]">graphic_eq</span>
            <span className="tracking-wide">પેમેન્ટ સફળતાપૂર્વક મળ્યું (Payment Received)</span>
          </button>

          {/* Secondary Outline Action: Cancel / New Bill */}
          <button
            type="button"
            className="w-full h-12 bg-surface-container-lowest text-primary border border-primary/40 rounded-xl font-headline-sm text-label-md flex items-center justify-center gap-2 hover:bg-surface-container active:scale-[0.98] transition-all"
            onClick={onBack}
          >
            <span className="material-symbols-outlined text-[20px]">close</span>
            <span>રદ કરો / નવું બિલ (Cancel / New Bill)</span>
          </button>
        </section>
      </main>

      {/* SUCCESS CONFIRMATION MODAL */}
      {showSuccessModal && (
        <div className="fixed inset-0 z-50 bg-primary/70 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-sm bg-surface-container-lowest rounded-2xl p-6 shadow-2xl border-2 border-secondary flex flex-col items-center text-center animate-in zoom-in-95">
            <div className="w-16 h-16 rounded-full bg-secondary-container flex items-center justify-center text-on-secondary-container mb-3 shadow-inner">
              <span className="material-symbols-outlined text-[38px] material-symbols-fill text-secondary">
                check_circle
              </span>
            </div>
            <span className="font-label-sm text-label-sm uppercase tracking-wider text-secondary font-bold mb-1">
              સફળ વ્યવહાર • VERIFIED
            </span>
            <h3 className="font-headline-lg text-headline-lg text-primary mb-1 text-2xl font-bold">
              ₹ {amount.toLocaleString('en-IN')} પ્રાપ્ત થયા
            </h3>
            <p className="font-body-md text-body-md text-on-surface-variant mb-4">
              {config.shopName} ખાતામાં જમા થઈ ગયા છે.
            </p>
            <div className="w-full py-2.5 px-3 bg-surface-container rounded-lg flex items-center justify-between text-body-sm font-mono text-on-surface-variant mb-5">
              <span>UPI Ref: {generatedRef}</span>
              <span className="text-secondary font-bold">સફળ</span>
            </div>
            <button
              type="button"
              className="w-full h-12 bg-primary text-on-primary rounded-xl font-label-lg font-bold active:scale-95 transition-transform"
              onClick={onBack}
            >
              નવી એન્ટ્રી કરો (Done)
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
