import React, { useState } from 'react';
import confetti from 'canvas-confetti';
import { useAuth, SUPER_ADMIN_NAME, SUPER_ADMIN_MOBILE } from '../context/AuthContext';
import { MerchantConfig, SubscriptionPlan } from '../types';
import { QRCodeDisplay } from './QRCodeDisplay';
import { speakLicenseAnnouncement } from '../utils/audio';

interface PlansScreenProps {
  config: MerchantConfig;
  onActivateLicense: (key: string, tier: '1Month' | '1Year' | 'Lifetime', expiryDate: string) => void;
  onOpenAdminPortal?: () => void;
  onTriggerSoundboxBanner: (msg: string) => void;
}

export const PlansScreen: React.FC<PlansScreenProps> = ({
  config,
  onActivateLicense,
  onOpenAdminPortal,
  onTriggerSoundboxBanner,
}) => {
  const { bankDetails, plans, isSuperAdmin, isAdmin } = useAuth();

  const [selectedPlan, setSelectedPlan] = useState<SubscriptionPlan | null>(() => {
    return plans.find((p) => p.duration === '1Year') || plans[0] || null;
  });

  const [inputKey, setInputKey] = useState('');
  const [copyToast, setCopyToast] = useState<string | null>(null);
  const [activationSuccess, setActivationSuccess] = useState<string | null>(null);

  const approvedPlans = plans.filter((p) => p.status === 'approved');

  const copyToClipboard = (text: string, label: string) => {
    navigator.clipboard?.writeText(text).catch(() => {});
    setCopyToast(`${label} કોપી થઈ ગયું: ${text}`);
    setTimeout(() => setCopyToast(null), 2500);
  };

  const handleActivate = () => {
    const key = inputKey.trim() || 'VYAPAR-GOLD-2026';
    let tier: '1Month' | '1Year' | 'Lifetime' = '1Year';
    let expiry = '31 માર્ચ 2027';

    if (key.includes('LFE') || key.includes('LIFE') || key.includes('PRO')) {
      tier = 'Lifetime';
      expiry = 'કાયમી અનલિમિટેડ';
    } else if (key.includes('M01') || key.includes('MONTH') || key.includes('STARTER')) {
      tier = '1Month';
      expiry = '30 દિવસ વિસ્તૃત';
    }

    onActivateLicense(key, tier, expiry);
    speakLicenseAnnouncement(config.shopName);
    onTriggerSoundboxBanner(`"${config.shopName}: MyPay લાઈસન્સ સક્રિય થયું!"`);

    try {
      confetti({ particleCount: 120, spread: 85, origin: { y: 0.6 } });
    } catch {}

    setActivationSuccess(`લાઈસન્સ સફળતાપૂર્વક સક્રિય થયું! વેલિડિટી: ${expiry}`);
    setInputKey('');
    setTimeout(() => setActivationSuccess(null), 6000);
  };

  const handleUseDemo = () => {
    setInputKey('VYAPAR-GOLD-2026');
  };

  const handlePasteKey = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text) setInputKey(text.trim().toUpperCase());
      else setInputKey('VP-9482-GOLD-2026');
    } catch {
      setInputKey('VP-9482-GOLD-2026');
    }
  };

  // UPI Payment URL for the selected subscription plan paying directly to SBI account
  const sbiUpiId = bankDetails.upiId || '9824775135@sbi';
  const payAmount = selectedPlan ? selectedPlan.price : 999;
  const payNote = encodeURIComponent(`MyPay ${selectedPlan?.name || 'Subscription'}`);
  const sbiUpiUrl = `upi://pay?pa=${encodeURIComponent(sbiUpiId)}&pn=${encodeURIComponent(
    bankDetails.accountHolder
  )}&am=${payAmount}&cu=INR&tn=${payNote}`;

  return (
    <div className="w-full max-w-md md:max-w-xl mx-auto pt-16 pb-24 px-3 md:px-4 space-y-4 font-body-md select-none">
      {/* Toast Notification */}
      {copyToast && (
        <div className="fixed top-16 left-1/2 -translate-x-1/2 z-50 bg-primary text-white text-xs px-4 py-2 rounded-full shadow-lg border border-white/20 animate-in fade-in slide-in-from-top-2">
          {copyToast}
        </div>
      )}

      {/* Hero Badge */}
      <div className="bg-gradient-to-r from-primary to-[#002447] text-white p-4 rounded-2xl shadow-sm border border-outline/20">
        <div className="flex items-center justify-between mb-2">
          <span className="text-[10px] bg-secondary-fixed text-primary px-2.5 py-0.5 rounded-full font-bold uppercase tracking-wider">
            Official MyPay Subscription
          </span>
          <span className="text-[11px] text-surface-bright/80 font-mono">
            {config.isLicensed ? `Status: Active (${config.licenseTier})` : `Trial: ${config.trialDaysLeft} Days`}
          </span>
        </div>
        <h2 className="text-lg font-bold font-headline-sm">MyPay સબ્સ્ક્રિપ્શન પ્લાન્સ & લાઈસન્સ</h2>
        <p className="text-xs text-surface-bright/80 mt-1 leading-relaxed">
          અમર્યાદિત UPI કલેક્શન, ઓડિયો સાઉન્ડબોક્સ ઘોષણા અને SBI ડાયરેક્ટ સેટલમેન્ટ મેળવવા માટે પ્લાન સક્રિય કરો.
        </p>
      </div>

      {/* Official SBI Bank Card (Requested: All subscription payment goes to SBI, a/c: 3211187661, ifsc: sbin0009399) */}
      <div className="bg-surface-container-lowest rounded-2xl border-2 border-primary/30 p-4 shadow-xs relative overflow-hidden space-y-3">
        <div className="flex items-start justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-10 h-10 rounded-xl bg-primary text-white flex items-center justify-center font-bold text-sm shadow-xs">
              SBI
            </div>
            <div>
              <div className="flex items-center gap-1.5">
                <h3 className="font-bold text-primary text-sm font-headline-sm">{bankDetails.bankName}</h3>
                <span className="text-[9px] bg-secondary-container text-secondary px-1.5 py-0.2 rounded font-bold">
                  Official A/c
                </span>
              </div>
              <p className="text-[11px] text-on-surface-variant font-label-sm">
                સબ્સ્ક્રિપ્શન ફી જમા કરાવવાનું સત્તાવાર ખાતું
              </p>
            </div>
          </div>

          {isSuperAdmin && onOpenAdminPortal && (
            <button
              onClick={onOpenAdminPortal}
              className="text-[10px] bg-amber-100 text-amber-900 border border-amber-300 px-2 py-1 rounded-lg font-bold hover:bg-amber-200 cursor-pointer"
            >
              બદલો (SuperAdmin)
            </button>
          )}
        </div>

        {/* Bank Credentials Bento */}
        <div className="bg-surface-container-low p-3 rounded-xl border border-outline-variant/60 space-y-2 text-xs">
          <div className="flex items-center justify-between pb-1.5 border-b border-outline-variant/40">
            <span className="text-on-surface-variant font-medium">SBI એકાઉન્ટ નંબર:</span>
            <div className="flex items-center gap-1.5">
              <strong className="font-mono text-sm tracking-wider text-primary">{bankDetails.accountNumber}</strong>
              <button
                onClick={() => copyToClipboard(bankDetails.accountNumber, 'SBI એકાઉન્ટ નંબર')}
                className="p-1 rounded hover:bg-surface-container active:scale-95 text-secondary"
                title="એકાઉન્ટ નંબર કોપી કરો"
              >
                <span className="material-symbols-outlined text-[16px]">content_copy</span>
              </button>
            </div>
          </div>

          <div className="flex items-center justify-between pb-1.5 border-b border-outline-variant/40">
            <span className="text-on-surface-variant font-medium">IFSC કોડ:</span>
            <div className="flex items-center gap-1.5">
              <strong className="font-mono text-xs tracking-wider text-secondary uppercase font-bold">
                {bankDetails.ifscCode}
              </strong>
              <button
                onClick={() => copyToClipboard(bankDetails.ifscCode, 'IFSC કોડ')}
                className="p-1 rounded hover:bg-surface-container active:scale-95 text-secondary"
                title="IFSC કોપી કરો"
              >
                <span className="material-symbols-outlined text-[16px]">content_copy</span>
              </button>
            </div>
          </div>

          <div className="flex items-center justify-between pb-1.5 border-b border-outline-variant/40">
            <span className="text-on-surface-variant font-medium">ખાતાધારક (Beneficiary):</span>
            <span className="font-bold text-primary">{bankDetails.accountHolder}</span>
          </div>

          <div className="flex items-center justify-between">
            <span className="text-on-surface-variant font-medium">UPI VPA:</span>
            <div className="flex items-center gap-1.5">
              <span className="font-mono text-xs text-primary">{sbiUpiId}</span>
              <button
                onClick={() => copyToClipboard(sbiUpiId, 'SBI UPI VPA')}
                className="p-1 rounded hover:bg-surface-container active:scale-95 text-secondary"
                title="UPI ID કોપી કરો"
              >
                <span className="material-symbols-outlined text-[16px]">content_copy</span>
              </button>
            </div>
          </div>
        </div>

        {/* Security badge: detail change by only SuperAdmin */}
        <div className="bg-amber-50 border border-amber-200/80 rounded-xl p-2.5 flex items-center gap-2 text-[11px] text-amber-900">
          <span className="material-symbols-outlined text-[18px] text-amber-700 material-symbols-fill shrink-0">
            shield
          </span>
          <p className="leading-tight">
            <strong>સુરક્ષા નિયમ:</strong> આ બેંક ખાતાની વિગતો ફક્ત સુપર એડમિન (<strong>{SUPER_ADMIN_NAME}</strong>) દ્વારા જ બદલી શકાય છે.
          </p>
        </div>
      </div>

      {/* Subscription Plans Selector */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="font-bold text-sm text-primary flex items-center gap-1.5">
            <span className="material-symbols-outlined text-secondary text-base">subscriptions</span>
            <span>સબ્સ્ક્રિપ્શન પ્લાન પસંદ કરો ({approvedPlans.length})</span>
          </h3>
          <span className="text-[10px] bg-secondary-container text-secondary px-2 py-0.5 rounded-full font-bold">
            SuperAdmin Approved
          </span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-2.5">
          {approvedPlans.map((plan) => {
            const isSelected = selectedPlan?.id === plan.id;
            return (
              <div
                key={plan.id}
                onClick={() => setSelectedPlan(plan)}
                className={`p-3.5 rounded-2xl border-2 cursor-pointer transition-all relative flex flex-col justify-between ${
                  isSelected
                    ? 'border-secondary bg-secondary-container/20 shadow-xs ring-1 ring-secondary'
                    : 'border-outline-variant bg-surface-container-lowest hover:border-outline'
                }`}
              >
                {plan.duration === '1Year' && (
                  <span className="absolute -top-2.5 right-3 bg-secondary text-white text-[9px] font-bold px-2 py-0.5 rounded-full shadow-2xs">
                    સૌથી લોકપ્રિય
                  </span>
                )}
                {plan.duration === 'Lifetime' && (
                  <span className="absolute -top-2.5 right-3 bg-amber-500 text-white text-[9px] font-bold px-2 py-0.5 rounded-full shadow-2xs">
                    કાયમી બચત
                  </span>
                )}

                <div>
                  <div className="flex items-center justify-between">
                    <h4 className="font-bold text-xs text-primary">{plan.name}</h4>
                    {isSelected && (
                      <span className="material-symbols-outlined text-secondary text-base material-symbols-fill">
                        check_circle
                      </span>
                    )}
                  </div>
                  <p className="text-[11px] text-on-surface-variant mt-1 leading-snug">
                    {plan.description || `વેલિડિટી: ${plan.duration}`}
                  </p>
                </div>

                <div className="pt-2 mt-2 border-t border-outline-variant/40 flex items-baseline justify-between">
                  <span className="text-[10px] text-outline font-semibold">ચાર્જ:</span>
                  <span className="text-base font-bold text-primary font-headline-sm">
                    ₹{plan.price}
                  </span>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* Dynamic Payment QR for the selected plan */}
      {selectedPlan && (
        <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant p-4 shadow-xs text-center space-y-3">
          <div className="flex items-center justify-between pb-2 border-b border-outline-variant/40 text-xs">
            <span className="font-semibold text-primary">
              પસંદ કરેલ: <strong className="text-secondary">{selectedPlan.name}</strong>
            </span>
            <span className="font-bold text-base text-primary">₹{selectedPlan.price}</span>
          </div>

          <p className="text-xs text-on-surface-variant">
            આ QR સ્કેન કરીને સીધા <strong>SBI ખાતામાં</strong> ₹{selectedPlan.price} ની ચુકવણી કરો:
          </p>

          <div className="flex justify-center py-1">
            <QRCodeDisplay
              upiId={sbiUpiId}
              payeeName={bankDetails.accountHolder}
              amount={payAmount}
              size={180}
            />
          </div>

          <div className="flex items-center justify-center gap-2 text-[11px] text-on-surface-variant font-mono">
            <span>UPI ID: {sbiUpiId}</span>
            <span>•</span>
            <span>A/c: {bankDetails.accountNumber}</span>
          </div>

          {/* Payment Apps strip */}
          <div className="flex items-center justify-center gap-2 pt-1">
            <span className="px-2 py-0.5 bg-surface-container text-[10px] font-bold rounded text-primary">
              Google Pay
            </span>
            <span className="px-2 py-0.5 bg-surface-container text-[10px] font-bold rounded text-primary">
              PhonePe
            </span>
            <span className="px-2 py-0.5 bg-surface-container text-[10px] font-bold rounded text-primary">
              Paytm
            </span>
            <span className="px-2 py-0.5 bg-surface-container text-[10px] font-bold rounded text-primary">
              BHIM UPI
            </span>
          </div>
        </div>
      )}

      {/* Merchant License Key Activation Box */}
      <div className="bg-surface-container-lowest rounded-2xl border-2 border-secondary/40 p-4 shadow-xs space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="w-8 h-8 rounded-lg bg-secondary/10 text-secondary flex items-center justify-center">
              <span className="material-symbols-outlined text-lg">vpn_key</span>
            </div>
            <div>
              <h4 className="font-bold text-xs text-primary">લાઈસન્સ કી એક્ટિવેશન</h4>
              <p className="text-[10px] text-on-surface-variant">કી દાખલ કરો અને પૂર્ણ વર્ઝન અનલૉક કરો</p>
            </div>
          </div>
          <button
            onClick={handleUseDemo}
            className="text-[10px] text-primary font-bold bg-surface-container hover:bg-surface-container-high px-2 py-1 rounded-lg border border-outline-variant/60 cursor-pointer"
          >
            ડેમો કી વાપરો
          </button>
        </div>

        {activationSuccess && (
          <div className="p-2.5 bg-secondary-container text-secondary text-xs font-bold rounded-xl flex items-center gap-2 animate-in fade-in">
            <span className="material-symbols-outlined text-base">verified</span>
            <span>{activationSuccess}</span>
          </div>
        )}

        <div className="space-y-2">
          <div className="relative">
            <input
              type="text"
              value={inputKey}
              onChange={(e) => setInputKey(e.target.value.toUpperCase())}
              placeholder="VP-XXXX-GOLD-2026 દાખલ કરો"
              className="w-full bg-surface border border-outline-variant rounded-xl pl-3 pr-20 py-2.5 font-mono text-xs font-bold uppercase text-primary tracking-wider focus:border-secondary focus:outline-none"
            />
            <button
              onClick={handlePasteKey}
              type="button"
              className="absolute right-2 top-1/2 -translate-y-1/2 bg-surface-container hover:bg-surface-container-high text-primary text-[10px] font-bold px-2 py-1 rounded-lg border border-outline-variant cursor-pointer"
            >
              પેસ્ટ કરો
            </button>
          </div>

          <button
            onClick={handleActivate}
            type="button"
            className="w-full py-3 bg-secondary text-white font-bold rounded-xl shadow-xs hover:bg-secondary/90 active:scale-95 transition-all text-xs flex items-center justify-center gap-1.5 cursor-pointer"
          >
            <span className="material-symbols-outlined text-base material-symbols-fill">verified_user</span>
            <span>ચકાસો અને એક્ટિવેટ કરો (Activate License)</span>
          </button>
        </div>
      </div>

      {/* SuperAdmin Contact / WhatsApp Helpdesk */}
      <div className="bg-surface-container-low rounded-xl p-3 border border-outline-variant/60 flex items-center justify-between text-xs gap-2">
        <div>
          <p className="font-bold text-primary">સબ્સ્ક્રિપ્શન સપોર્ટ & હેલ્પડેસ્ક</p>
          <p className="text-[11px] text-on-surface-variant">
            સુપર એડમિન: <strong>{SUPER_ADMIN_NAME}</strong> (Mo: {SUPER_ADMIN_MOBILE})
          </p>
        </div>
        <div className="flex items-center gap-1.5 shrink-0">
          <button
            onClick={() => onOpenAdminPortal && onOpenAdminPortal()}
            className="px-2.5 py-1.5 bg-primary text-white font-bold rounded-lg text-xs flex items-center gap-1 hover:bg-primary/90 active:scale-95 cursor-pointer"
            title="સુપર એડમિન લૉગિન પોર્ટલ"
          >
            <span className="material-symbols-outlined text-[14px]">lock_open</span>
            <span>એડમિન લૉગિન</span>
          </button>
          <button
            onClick={() => {
              const msg = encodeURIComponent(
                `નમસ્તે શ્રી પ્રકાશભાઈ! મારે MyPay સબ્સ્ક્રિપ્શન પ્લાન લેવો છે. SBI A/c 3211187661 ની માહિતી આપશો.`
              );
              window.open(`https://api.whatsapp.com/send?phone=91${SUPER_ADMIN_MOBILE}&text=${msg}`, '_blank');
            }}
            className="px-2.5 py-1.5 bg-[#25D366] text-white font-bold rounded-lg text-xs flex items-center gap-1 hover:bg-[#1EBE5D] active:scale-95 cursor-pointer"
          >
            <span>WhatsApp</span>
          </button>
        </div>
      </div>
    </div>
  );
};
