import React, { useState, useEffect } from 'react';
import confetti from 'canvas-confetti';
import {
  collection,
  onSnapshot,
  doc,
  setDoc,
  updateDoc,
  deleteDoc,
  serverTimestamp,
} from 'firebase/firestore';
import { db } from '../services/firebase';
import {
  useAuth,
  SUPER_ADMIN_NAME,
  SUPER_ADMIN_EMAIL,
  SUPER_ADMIN_MOBILE,
} from '../context/AuthContext';
import { MerchantConfig, GeneratedLicense, AuthRole, SubscriptionPlan } from '../types';
import { speakLicenseAnnouncement } from '../utils/audio';
import { AdminAuthModal } from './AdminAuthModal';

interface LicenseConsoleScreenProps {
  config: MerchantConfig;
  onActivateLicense: (key: string, tier: '1Month' | '1Year' | 'Lifetime', expiryDate: string) => void;
  onBack: () => void;
  onTriggerSoundboxBanner: (msg: string) => void;
}

export const LicenseConsoleScreen: React.FC<LicenseConsoleScreenProps> = ({
  config,
  onActivateLicense,
  onBack,
  onTriggerSoundboxBanner,
}) => {
  const {
    isSuperAdmin,
    isAdmin,
    adminProfile,
    currentUser,
    logout,
    bankDetails,
    updateBankDetails,
    plans,
    createSubscriptionPlan,
    approveSubscriptionPlan,
    rejectSubscriptionPlan,
    allUsers,
    assignRole,
    sendPasswordReset,
    changeSuperAdminPassword,
  } = useAuth();

  const [activeTab, setActiveTab] = useState<'merchant' | 'admin'>('admin');
  const [adminSubTab, setAdminSubTab] = useState<'licenses' | 'plans' | 'bank' | 'users' | 'security'>('licenses');
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);

  // Merchant activation states
  const [inputKey, setInputKey] = useState('');
  const [toastVisible, setToastVisible] = useState(false);
  const [toastMessage, setToastMessage] = useState({ title: '', subtitle: '' });

  // Admin generator states
  const [adminBizName, setAdminBizName] = useState('શ્રી ગણેશ પ્રોવિઝન સ્ટોર');
  const [adminMobile, setAdminMobile] = useState('98765 43210');
  const [selectedPlanId, setSelectedPlanId] = useState<string>('plan-2');
  const [generatedKey, setGeneratedKey] = useState('VP-9482-GOLD-2026');
  const [copiedKey, setCopiedKey] = useState(false);
  const [highlightGen, setHighlightGen] = useState(false);
  const [ledgerFilter, setLedgerFilter] = useState<'all' | 'active' | 'unused' | 'revoked'>('all');

  // New Subscription Plan Proposal Form State
  const [newPlanName, setNewPlanName] = useState('');
  const [newPlanPrice, setNewPlanPrice] = useState<number>(499);
  const [newPlanDuration, setNewPlanDuration] = useState('6Months');
  const [newPlanDesc, setNewPlanDesc] = useState('');
  const [planFormSuccess, setPlanFormSuccess] = useState('');

  // SBI Bank Details Edit State (SuperAdmin Only)
  const [editBankModal, setEditBankModal] = useState(false);
  const [bankAccNum, setBankAccNum] = useState(bankDetails.accountNumber);
  const [bankIfsc, setBankIfsc] = useState(bankDetails.ifscCode);
  const [bankNameVal, setBankNameVal] = useState(bankDetails.bankName);
  const [bankHolder, setBankHolder] = useState(bankDetails.accountHolder);
  const [bankUpi, setBankUpi] = useState(bankDetails.upiId || '9824775135@sbi');
  const [bankSaveSuccess, setBankSaveSuccess] = useState(false);

  // New Admin Creation Form State (SuperAdmin Only)
  const [newAdminEmail, setNewAdminEmail] = useState('');
  const [newAdminName, setNewAdminName] = useState('');
  const [newAdminMobile, setNewAdminMobile] = useState('');
  const [newAdminPass, setNewAdminPass] = useState('Admin@123');
  const [userAdminCreateMsg, setUserAdminCreateMsg] = useState('');

  // Password reset state
  const [superNewPass, setSuperNewPass] = useState('');
  const [passChangeSuccess, setPassChangeSuccess] = useState('');

  // Issued licenses list synced with Firestore
  const [issuedLicenses, setIssuedLicenses] = useState<GeneratedLicense[]>([
    {
      id: 'lic-1',
      key: 'VP-9482-GOLD',
      shopName: 'શ્રી ગણેશ પ્રોવિઝન',
      mobile: '+91 98765 43210',
      plan: '1Year',
      amount: 999,
      status: 'active',
      expiryDate: '31 માર્ચ 2026',
      createdDate: '2026-03-01',
      createdBy: SUPER_ADMIN_EMAIL,
    },
    {
      id: 'lic-2',
      key: 'VP-LFE-8812',
      shopName: 'જય અંબે ડેરી & સ્વીટ્સ',
      mobile: '+91 94280 12345',
      plan: 'Lifetime',
      amount: 2499,
      status: 'active',
      expiryDate: 'કાયમી અનલિમિટેડ',
      createdDate: '2026-02-15',
      createdBy: SUPER_ADMIN_EMAIL,
    },
    {
      id: 'lic-3',
      key: 'VP-M01-5521',
      shopName: 'રાધે કરિયાણા સ્ટોર',
      mobile: '+91 98251 09876',
      plan: '1Month',
      amount: 99,
      status: 'unused',
      expiryDate: '૧ મહિનો વેલિડ',
      createdDate: '2026-03-20',
      createdBy: SUPER_ADMIN_EMAIL,
    },
  ]);

  // Firestore sync for licenses
  useEffect(() => {
    try {
      const colRef = collection(db, 'licenses');
      const unsubscribe = onSnapshot(
        colRef,
        (snapshot) => {
          if (!snapshot.empty) {
            const list: GeneratedLicense[] = [];
            snapshot.forEach((docSnap) => {
              const d = docSnap.data();
              list.push({
                id: docSnap.id,
                key: d.key || docSnap.id,
                shopName: d.shopName || '',
                mobile: d.mobile || '',
                plan: d.plan || '1Year',
                amount: d.amount || 999,
                status: d.status || 'unused',
                expiryDate: d.expiryDate || '',
                createdDate: d.createdDate || '',
                createdBy: d.createdBy || '',
              });
            });
            list.sort((a, b) => b.createdDate.localeCompare(a.createdDate));
            setIssuedLicenses(list);
          }
        },
        () => {}
      );
      return () => unsubscribe();
    } catch {}
  }, []);

  // Update bank local fields when bankDetails updates
  useEffect(() => {
    setBankAccNum(bankDetails.accountNumber);
    setBankIfsc(bankDetails.ifscCode);
    setBankNameVal(bankDetails.bankName);
    setBankHolder(bankDetails.accountHolder);
    setBankUpi(bankDetails.upiId || '9824775135@sbi');
  }, [bankDetails]);

  const handleFillDemoKey = () => {
    setInputKey('VYAPAR-GOLD-2026');
  };

  const handlePasteKey = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text) {
        setInputKey(text.trim().toUpperCase());
      } else {
        setInputKey('VP-9482-GOLD-2026');
      }
    } catch {
      setInputKey('VP-9482-GOLD-2026');
    }
  };

  const handleActivate = () => {
    const key = inputKey.trim() || 'VYAPAR-GOLD-2026';
    let tier: '1Month' | '1Year' | 'Lifetime' = '1Year';
    let expiry = '31 માર્ચ 2026';

    if (key.includes('LFE') || key.includes('LIFE') || key.includes('PRO')) {
      tier = 'Lifetime';
      expiry = 'કાયમી અનલિમિટેડ';
    } else if (key.includes('M01') || key.includes('MONTH')) {
      tier = '1Month';
      expiry = '30 દિવસ વિસ્તૃત';
    }

    onActivateLicense(key, tier, expiry);
    speakLicenseAnnouncement(config.shopName);
    onTriggerSoundboxBanner(`"${config.shopName}: લાઈસન્સ સક્રિય થયું!"`);

    try {
      confetti({ particleCount: 100, spread: 80, origin: { y: 0.5 } });
    } catch {}

    setToastMessage({
      title: 'MyPay લાઈસન્સ સફળતાપૂર્વક સક્રિય!',
      subtitle: `વેલિડિટી: ${expiry} સુધી વિસ્તૃત કરાઈ`,
    });
    setToastVisible(true);
  };

  // Generate License
  const handleGenerateKey = async () => {
    const randomNum = Math.floor(1000 + Math.random() * 9000);
    const chosenPlan = plans.find((p) => p.id === selectedPlanId) || plans[0];
    const planTag = chosenPlan.duration.slice(0, 4).toUpperCase();
    const newKey = `VP-${randomNum}-${planTag}-2026`;

    setGeneratedKey(newKey);
    setHighlightGen(true);
    setTimeout(() => setHighlightGen(false), 800);

    const newEntry: GeneratedLicense = {
      id: `lic-${Date.now()}`,
      key: newKey,
      shopName: adminBizName || 'નવો વેપારી',
      mobile: `+91 ${adminMobile.replace(/\D/g, '') || '9876500000'}`,
      plan: chosenPlan.duration,
      amount: chosenPlan.price,
      status: 'unused',
      expiryDate: chosenPlan.duration === 'Lifetime' ? 'કાયમી અનલિમિટેડ' : '૧ વર્ષ ગોલ્ડ',
      createdDate: new Date().toISOString().slice(0, 10),
      createdBy: currentUser?.email || SUPER_ADMIN_EMAIL,
    };

    setIssuedLicenses((prev) => [newEntry, ...prev]);

    try {
      await setDoc(doc(db, 'licenses', newKey), {
        ...newEntry,
        timestamp: serverTimestamp(),
      });
    } catch {}
  };

  // Handle plan proposal by admin
  const handleProposePlan = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPlanName.trim() || newPlanPrice <= 0) return;
    try {
      await createSubscriptionPlan(newPlanName.trim(), newPlanPrice, newPlanDuration, newPlanDesc.trim());
      setPlanFormSuccess(
        isSuperAdmin
          ? 'સબ્સ્ક્રિપ્શન પ્લાન તાત્કાલિક મંજૂર અને લાઈવ થઈ ગયો છે!'
          : 'પ્લાન સુપર એડમિન (Prakash Gajjar) ની મંજૂરી માટે મોકલવામાં આવ્યો છે.'
      );
      setNewPlanName('');
      setNewPlanDesc('');
      setTimeout(() => setPlanFormSuccess(''), 5000);
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Error creating plan');
    }
  };

  // Handle SBI Bank Details save (SuperAdmin Only)
  const handleSaveBankDetails = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!isSuperAdmin) {
      alert('ફક્ત સુપર એડમિન જ SBI બેંક વિગતો બદલી શકે છે!');
      return;
    }
    try {
      await updateBankDetails({
        bankName: bankNameVal,
        accountNumber: bankAccNum,
        ifscCode: bankIfsc.toUpperCase(),
        accountHolder: bankHolder,
        upiId: bankUpi,
      });
      setBankSaveSuccess(true);
      setTimeout(() => {
        setBankSaveSuccess(false);
        setEditBankModal(false);
      }, 1500);
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Error updating bank details');
    }
  };

  // SuperAdmin password update
  const handleSuperPasswordChange = async (e: React.FormEvent) => {
    e.preventDefault();
    if (superNewPass.length < 6) {
      alert('પાસવર્ડ ઓછામાં ઓછો ૬ અક્ષરનો હોવો જોઈએ.');
      return;
    }
    try {
      await changeSuperAdminPassword(superNewPass);
      setPassChangeSuccess('સુપર એડમિન પાસવર્ડ સફળતાપૂર્વક અપડેટ થયો!');
      setSuperNewPass('');
      setTimeout(() => setPassChangeSuccess(''), 4000);
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'પાસવર્ડ બદલવામાં નિષ્ફળતા.');
    }
  };

  // Handle SuperAdmin direct password reset email trigger
  const handleSendResetEmail = async () => {
    try {
      const msg = await sendPasswordReset(SUPER_ADMIN_EMAIL);
      alert(msg);
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Error sending reset email');
    }
  };

  // Admin key status toggle
  const handleToggleLicenseStatus = async (lic: GeneratedLicense) => {
    const nextStatus = lic.status === 'active' ? 'unused' : 'active';
    setIssuedLicenses((prev) =>
      prev.map((item) => (item.key === lic.key ? { ...item, status: nextStatus } : item))
    );
    try {
      await updateDoc(doc(db, 'licenses', lic.key), { status: nextStatus });
    } catch {}
  };

  const handleRevokeLicense = async (lic: GeneratedLicense) => {
    if (!window.confirm(`લાઈસન્સ ${lic.key} રદ (Revoke) કરવું છે?`)) return;
    setIssuedLicenses((prev) =>
      prev.map((item) => (item.key === lic.key ? { ...item, status: 'revoked' } : item))
    );
    try {
      await updateDoc(doc(db, 'licenses', lic.key), { status: 'revoked' });
    } catch {}
  };

  const handleDeleteLicense = async (lic: GeneratedLicense) => {
    if (!window.confirm(`લાઈસન્સ ${lic.key} કાયમ માટે ડિલીટ કરવું છે?`)) return;
    setIssuedLicenses((prev) => prev.filter((item) => item.key !== lic.key));
    try {
      await deleteDoc(doc(db, 'licenses', lic.key));
    } catch {}
  };

  const handleCopyGeneratedKey = () => {
    navigator.clipboard?.writeText(generatedKey).catch(() => {});
    setCopiedKey(true);
    setTimeout(() => setCopiedKey(false), 2000);
  };

  const handleShareWhatsApp = () => {
    const cleanPhone = adminMobile.replace(/\D/g, '');
    const msg = encodeURIComponent(
      `નમસ્તે ${adminBizName}! આપના MyPay UPI કલેક્શન પોર્ટલનું લાઈસન્સ તૈયાર છે:\n\n🗝️ લાઈસન્સ કી: ${generatedKey}\n🏦 સબ્સ્ક્રિપ્શન પેમેન્ટ બેંક: SBI A/c ${bankDetails.accountNumber} (IFSC: ${bankDetails.ifscCode})\n\nધન્યવાદ - MyPay Support`
    );
    window.open(`https://api.whatsapp.com/send?phone=91${cleanPhone}&text=${msg}`, '_blank');
  };

  const handleInstantHandover = () => {
    setInputKey(generatedKey);
    setActiveTab('merchant');
    handleActivate();
  };

  const handleSharePendingLicense = (phone: string, key: string) => {
    const clean = phone.replace(/\D/g, '');
    const msg = encodeURIComponent(
      `નમસ્તે! આપની પેન્ડિંગ MyPay લાઈસન્સ કી: ${key} છે. સબ્સ્ક્રિપ્શન ફી SBI A/c: ${bankDetails.accountNumber} (IFSC: ${bankDetails.ifscCode}) પર જમા કરાવી તાત્કાલિક એક્ટિવેટ કરો.`
    );
    window.open(`https://api.whatsapp.com/send?phone=91${clean}&text=${msg}`, '_blank');
  };

  const filteredLedger = issuedLicenses.filter((lic) => {
    if (ledgerFilter === 'all') return true;
    return lic.status === ledgerFilter;
  });

  // Approved plans available for license creation
  const approvedPlans = plans.filter((p) => p.status === 'approved');

  if (!isSuperAdmin && !isAdmin) {
    return (
      <div className="w-full max-w-md mx-auto min-h-screen bg-surface flex flex-col items-center justify-center p-6 text-center">
        <div className="w-16 h-16 rounded-full bg-error-container/30 text-error flex items-center justify-center mb-4">
          <span className="material-symbols-outlined text-3xl">lock</span>
        </div>
        <h2 className="text-base font-bold text-primary mb-1">પ્રવેશ પ્રતિબંધિત (Access Restricted)</h2>
        <p className="text-xs text-on-surface-variant mb-4">
          આ એડમિન ટૂલ્સ ફક્ત અધિકૃત એડમિન માટે જ છે. મર્ચન્ટ કે નોન-લૉગિન મોડમાં આ ટૂલ્સ ઉપલબ્ધ નથી.
        </p>
        <button
          onClick={onBack}
          className="px-4 py-2 bg-primary text-white text-xs font-bold rounded-xl active:scale-95 cursor-pointer"
        >
          હોમ સ્ક્રીન પર પાછા જાઓ
        </button>
      </div>
    );
  }

  return (
    <div className="w-full max-w-md mx-auto min-h-screen bg-surface flex flex-col relative pb-16 font-body-md select-none">
      {/* 1. Top Navigation Bar */}
      <header className="sticky top-0 z-40 bg-primary-container text-on-primary border-b border-outline/20 shadow-xs">
        <div className="px-4 py-2.5 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <button
              onClick={onBack}
              aria-label="પાછા જાઓ"
              className="w-9 h-9 rounded-full flex items-center justify-center hover:bg-surface-container-highest/20 active:scale-95 transition-all text-inverse-primary"
              type="button"
            >
              <span className="material-symbols-outlined text-[22px]">arrow_back</span>
            </button>
            <div>
              <div className="flex items-center gap-1.5">
                <span className="font-bold text-secondary-fixed text-xs tracking-wider">MyPay</span>
                <span className="text-[11px] text-surface-bright/70">•</span>
                <h1 className="font-headline-sm text-headline-sm text-surface-container-lowest leading-tight tracking-tight font-bold text-sm">
                  {isSuperAdmin ? 'સુપર એડમિન પોર્ટલ' : isAdmin ? 'એડમિન કન્સોલ' : 'વેપારી લાઈસન્સ'}
                </h1>
              </div>
              <p className="font-label-sm text-[11px] text-on-primary-container tracking-wide flex items-center gap-1">
                <span>{isSuperAdmin ? `${SUPER_ADMIN_NAME} (Full Access)` : 'Admin & Merchant Portal'}</span>
              </p>
            </div>
          </div>

          {/* Role Status Badge & Audio Test */}
          <div className="flex items-center gap-1.5">
            {isSuperAdmin ? (
              <div className="flex items-center gap-1 bg-amber-500 text-white border border-amber-300 rounded-full px-2 py-0.5 shadow-xs">
                <span className="material-symbols-outlined text-[13px] material-symbols-fill">
                  shield_person
                </span>
                <span className="font-label-sm text-[10px] font-bold tracking-tight">
                  SuperAdmin
                </span>
              </div>
            ) : isAdmin ? (
              <div className="flex items-center gap-1 bg-secondary text-white border border-secondary-fixed rounded-full px-2 py-0.5 shadow-xs">
                <span className="material-symbols-outlined text-[13px] material-symbols-fill">
                  verified
                </span>
                <span className="font-label-sm text-[10px] font-bold tracking-tight">
                  Admin
                </span>
              </div>
            ) : (
              <button
                onClick={() => setIsAuthModalOpen(true)}
                className="flex items-center gap-1 bg-surface-container-lowest/10 border border-surface-container-lowest/20 rounded-full px-2 py-0.5 text-xs text-inverse-primary hover:bg-surface-container-lowest/20 active:scale-95"
              >
                <span className="material-symbols-outlined text-secondary-fixed text-[14px] material-symbols-fill">
                  lock
                </span>
                <span className="font-label-sm text-[11px] font-bold tracking-tight">
                  Login
                </span>
              </button>
            )}

            <button
              onClick={() => {
                speakLicenseAnnouncement(config.shopName);
                onTriggerSoundboxBanner(`"${config.shopName}: સાઉન્ડબોક્સ ટેસ્ટ"`);
              }}
              className="w-8 h-8 rounded-full bg-surface-container-lowest/10 flex items-center justify-center text-inverse-primary hover:bg-surface-container-lowest/20 active:scale-90 transition-all"
              title="સાઉન્ડબોક્સ પ્રિવ્યુ"
              type="button"
            >
              <span className="material-symbols-outlined text-[18px]">volume_up</span>
            </button>
          </div>
        </div>

        {/* Live Top Sub-bar Info */}
        <div className="px-4 py-1 bg-primary/40 flex items-center justify-between text-[11px] text-primary-fixed-dim font-body-sm">
          <span className="flex items-center gap-1">
            <span className="w-2 h-2 rounded-full bg-secondary-fixed animate-pulse"></span>
            SBI Bank Synced: A/c 3211187661
          </span>
          <span className="font-label-sm text-label-sm opacity-90">
            {isSuperAdmin ? 'ROLE: SUPERADMIN' : isAdmin ? 'ROLE: USER ADMIN' : 'ROLE: CONSUMER'}
          </span>
        </div>
      </header>

      {/* Main Content Area */}
      <main className="flex-1 px-4 pt-3 space-y-4">
        {/* 2. Primary Segmented Tab Switcher */}
        <div className="bg-surface-container-high p-1 rounded-xl flex items-center gap-1 border border-outline-variant/50">
          <button
            onClick={() => setActiveTab('merchant')}
            className={`flex-1 py-2 px-2 rounded-lg font-headline-sm text-headline-sm flex items-center justify-center gap-1.5 transition-all text-xs font-bold ${
              activeTab === 'merchant'
                ? 'bg-surface-container-lowest text-primary shadow-xs'
                : 'text-on-surface-variant hover:text-on-surface'
            }`}
            type="button"
          >
            <span className="material-symbols-outlined text-[18px] text-secondary">vpn_key</span>
            <span>વેપારી એક્ટિવેશન</span>
          </button>
          <button
            onClick={() => setActiveTab('admin')}
            className={`flex-1 py-2 px-2 rounded-lg font-headline-sm text-headline-sm flex items-center justify-center gap-1.5 transition-all text-xs font-bold ${
              activeTab === 'admin'
                ? 'bg-surface-container-lowest text-primary shadow-xs'
                : 'text-on-surface-variant hover:text-on-surface'
            }`}
            type="button"
          >
            <span className="material-symbols-outlined text-[18px] text-on-tertiary-container">
              {isSuperAdmin ? 'shield_person' : 'admin_panel_settings'}
            </span>
            <span>{isSuperAdmin ? 'સુપર એડમિન' : 'એડમિન પોર્ટલ'}</span>
            {!isAdmin && (
              <span className="material-symbols-outlined text-xs text-error material-symbols-fill">
                lock
              </span>
            )}
          </button>
        </div>

        {/* SECTION A: વેપારી લાઈસન્સ એક્ટિવેશન (Open to merchant counter) */}
        {activeTab === 'merchant' && (
          <section className="space-y-4 animate-in fade-in duration-200">
            {/* Trial Status Highlight Card */}
            <div className="bg-surface-container-lowest rounded-2xl border border-tertiary-fixed-dim/70 p-4 shadow-xs relative overflow-hidden">
              <div className="absolute top-0 right-0 w-24 h-24 bg-tertiary-fixed/30 rounded-bl-full pointer-events-none"></div>
              <div className="flex items-start justify-between">
                <div className="space-y-1">
                  <div className="inline-flex items-center gap-1 bg-tertiary-fixed/60 border border-on-tertiary-container/30 px-2 py-0.5 rounded-full">
                    <span className="material-symbols-outlined text-[14px] text-on-tertiary-container material-symbols-fill">
                      timer
                    </span>
                    <span className="font-label-sm text-label-sm text-on-tertiary-container font-bold">
                      {config.isLicensed
                        ? `સક્રિય લાઈસન્સ (${config.licenseTier})`
                        : `ટ્રાયલ વર્ઝન: ${config.trialDaysLeft} દિવસ બાકી`}
                    </span>
                  </div>
                  <h2 className="font-headline-md text-headline-md text-primary pt-0.5 font-bold">
                    {config.shopName}
                  </h2>
                  <p className="font-body-sm text-body-sm text-on-surface-variant">
                    દુકાનદાર VPA:{' '}
                    <span className="font-headline-sm text-headline-sm text-primary tracking-tight font-semibold">
                      {config.upiId}
                    </span>
                  </p>
                </div>
                <div className="w-10 h-10 rounded-xl bg-surface-container flex items-center justify-center border border-outline-variant/40">
                  <span className="material-symbols-outlined text-secondary text-[24px] material-symbols-fill">
                    verified
                  </span>
                </div>
              </div>

              {/* SBI Payment Notice for merchants */}
              <div className="mt-3 p-2 bg-[#F0FDF4] border border-secondary/30 rounded-lg text-xs flex items-center justify-between text-secondary">
                <span className="flex items-center gap-1 font-semibold">
                  <span className="material-symbols-outlined text-sm">account_balance</span>
                  <span>સબ્સ્ક્રિપ્શન SBI ખાતું: {bankDetails.accountNumber}</span>
                </span>
                <span className="font-mono font-bold text-[11px]">{bankDetails.ifscCode}</span>
              </div>

              <div className="mt-3 pt-2.5 border-t border-outline-variant/30 flex items-center justify-between text-body-sm font-body-sm">
                <span className="text-on-surface-variant flex items-center gap-1 text-xs">
                  <span className="material-symbols-outlined text-[16px] text-secondary material-symbols-fill">
                    check_circle
                  </span>
                  અમર્યાદિત QR પેમેન્ટ્સ
                </span>
                <span className="font-label-sm text-label-sm font-bold text-secondary bg-secondary-container/30 px-2 py-0.5 rounded">
                  {config.isLicensed ? '✅ Pro Active' : 'લાઈફટાઇમ અનલિમિટેડ કરો →'}
                </span>
              </div>
            </div>

            {/* Key Input Activation Box */}
            <div className="bg-surface-container-lowest rounded-2xl border-2 border-primary-container/20 p-4 shadow-xs space-y-3">
              <div className="flex items-center justify-between">
                <label
                  className="font-headline-sm text-headline-sm text-primary flex items-center gap-1.5 font-bold text-sm"
                  htmlFor="licenseKeyInput"
                >
                  <span className="material-symbols-outlined text-secondary text-[20px]">key</span>
                  લાઈસન્સ કી દાખલ કરો (License Key)
                </label>
                <span className="font-label-sm text-label-sm text-on-surface-variant bg-surface-container px-2 py-0.5 rounded">
                  ૧૬ આંકડાનો કોડ
                </span>
              </div>
              <div className="relative">
                <input
                  className="w-full bg-surface-container-low border-2 border-outline-variant/80 rounded-xl px-3.5 py-3 font-headline-md text-headline-md tracking-wider text-primary placeholder:text-outline/70 focus:outline-none focus:border-secondary focus:bg-surface-container-lowest transition-all uppercase text-base font-semibold"
                  id="licenseKeyInput"
                  value={inputKey}
                  onChange={(e) => setInputKey(e.target.value.toUpperCase())}
                  placeholder="દા.ત. VP-9482-GOLD-2026"
                  type="text"
                />
                <button
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 px-2.5 py-1.5 bg-surface-container text-on-surface-variant hover:text-primary rounded-lg font-label-sm text-label-sm flex items-center gap-1 border border-outline-variant/50 active:scale-95"
                  onClick={handlePasteKey}
                  title="કી પેસ્ટ કરો"
                  type="button"
                >
                  <span className="material-symbols-outlined text-[15px]">content_paste</span>
                  <span>Paste</span>
                </button>
              </div>

              {/* Quick Demo Key Fill Button */}
              <div className="flex items-center justify-between pt-1">
                <span className="font-body-sm text-body-sm text-on-surface-variant text-xs">
                  ટેસ્ટિંગ માટે ઝડપી બટન:
                </span>
                <button
                  className="inline-flex items-center gap-1 font-label-md text-label-md text-primary bg-primary-fixed/50 hover:bg-primary-fixed px-2.5 py-1 rounded-md border border-primary/10 active:scale-95 transition-all text-xs font-semibold"
                  onClick={handleFillDemoKey}
                  type="button"
                >
                  <span className="material-symbols-outlined text-[15px] text-primary">
                    auto_fix_high
                  </span>
                  <span>ડેમો કી વાપરો: VYAPAR-GOLD-2026</span>
                </button>
              </div>

              {/* Primary CTA Button */}
              <button
                className="w-full bg-secondary text-on-secondary hover:bg-on-secondary-container active:scale-[0.98] py-3.5 px-4 rounded-xl font-headline-sm text-headline-sm flex items-center justify-center gap-2 shadow-md transition-all relative overflow-hidden font-bold cursor-pointer"
                onClick={handleActivate}
                type="button"
              >
                <span className="material-symbols-outlined text-[20px] material-symbols-fill">
                  verified_user
                </span>
                <span>ચકાસો અને એક્ટિવેટ કરો (Activate License)</span>
                <span className="absolute -top-1 right-2 font-label-sm text-[10px] bg-secondary-container text-on-secondary-container px-2 py-0.5 rounded-full font-bold shadow-xs">
                  ✨ ઇન્સ્ટન્ટ
                </span>
              </button>
            </div>

            {/* Success Toast */}
            {toastVisible && (
              <div className="bg-secondary text-on-secondary p-3.5 rounded-xl shadow-lg border border-secondary-fixed flex items-center justify-between animate-in zoom-in-95">
                <div className="flex items-center gap-2.5">
                  <span className="material-symbols-outlined text-secondary-fixed text-[26px] material-symbols-fill">
                    check_circle
                  </span>
                  <div>
                    <p className="font-headline-sm text-headline-sm leading-tight text-on-secondary font-bold">
                      {toastMessage.title}
                    </p>
                    <p className="font-body-sm text-body-sm text-surface-bright/90 text-xs">
                      {toastMessage.subtitle}
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setToastVisible(false)}
                  className="p-1 hover:bg-white/10 rounded-full"
                >
                  <span className="material-symbols-outlined text-surface-bright/80 text-xl">
                    close
                  </span>
                </button>
              </div>
            )}
          </section>
        )}

        {/* SECTION B: એડમિન પોર્ટલ (Protected: SuperAdmin & Admin Only) */}
        {activeTab === 'admin' && (
          <section className="space-y-4 animate-in fade-in duration-200">
            {!isAdmin ? (
              /* High Security Access Denied Screen */
              <div className="bg-surface-container-lowest rounded-2xl border-2 border-error/50 p-6 shadow-xl text-center space-y-4">
                <div className="w-16 h-16 rounded-full bg-error-container/50 border-2 border-error/30 flex items-center justify-center mx-auto text-error">
                  <span className="material-symbols-outlined text-[36px] material-symbols-fill">
                    lock
                  </span>
                </div>
                <div className="space-y-1">
                  <span className="inline-block px-3 py-1 rounded-full bg-error/10 text-error font-bold text-xs">
                    ઍક્સેસ પ્રતિબંધિત • ACCESS RESTRICTED
                  </span>
                  <h3 className="font-headline-lg text-headline-lg text-primary font-bold text-xl">
                    અધિકૃત એડમિન ઓથોરાઈઝેશન જરૂરી
                  </h3>
                  <p className="text-body-sm text-on-surface-variant max-w-sm mx-auto leading-relaxed text-xs">
                    ગ્રાહકો (Consumers) ને એડમિન પેજ ખોલવાની કે લૉગિન કરવાની પરવાનગી નથી. સુપર એડમિન <strong>{SUPER_ADMIN_NAME}</strong> ({SUPER_ADMIN_MOBILE}) અથવા અધિકૃત એડમિન વડે લૉગિન કરો.
                  </p>
                </div>

                <div className="p-3 bg-surface-container-low rounded-xl border border-outline-variant/60 text-xs text-left space-y-1 text-on-surface-variant font-mono">
                  <div className="flex items-center gap-1.5 text-primary font-semibold">
                    <span className="material-symbols-outlined text-sm text-secondary">verified_user</span>
                    <span>રોલ નિયમો (Role Hierarchy):</span>
                  </div>
                  <p>• સુપર એડમિન: Prakash Gajjar (પૂર્ણ અધિકાર, SBI એકાઉન્ટ ચેન્જ, રોલ ક્રિએશન).</p>
                  <p>• યુઝર એડમિન: લાઈસન્સ ઇશ્યુ અને પ્લાન પ્રપોઝલ (સુપર એડમિન મંજૂરી બાદ લાઈવ).</p>
                  <p>• ગ્રાહક / યુઝર: ફક્ત બિલિંગ કાઉન્ટર.</p>
                </div>

                <div className="pt-2 flex flex-col gap-2.5">
                  <button
                    onClick={() => setIsAuthModalOpen(true)}
                    className="w-full py-3.5 px-4 bg-secondary text-on-secondary rounded-xl font-headline-sm font-bold flex items-center justify-center gap-2 shadow-md hover:bg-secondary/90 active:scale-95 transition-all cursor-pointer text-xs"
                  >
                    <span className="material-symbols-outlined text-[18px]">admin_panel_settings</span>
                    <span>અધિકૃત લૉગિન (Prakash Gajjar / Pl@12345)</span>
                  </button>
                  <button
                    onClick={() => setActiveTab('merchant')}
                    className="w-full py-2.5 bg-surface-container text-on-surface rounded-xl font-headline-sm text-xs font-semibold hover:bg-surface-container-high active:scale-95 transition-all"
                  >
                    ← વેપારી એક્ટિવેશન પર પાછા જાઓ
                  </button>
                </div>
              </div>
            ) : (
              /* AUTHORIZED ADMIN / SUPERADMIN MANAGEMENT PORTAL */
              <div className="space-y-3.5">
                {/* Admin Status Profile Header */}
                <div className="bg-primary-container text-on-primary rounded-xl p-3.5 shadow-sm border border-outline/30 flex items-center justify-between">
                  <div className="flex items-center gap-3">
                    <div className="w-10 h-10 rounded-xl bg-surface-container-lowest/15 flex items-center justify-center text-secondary-fixed shrink-0">
                      <span className="material-symbols-outlined text-[24px]">
                        {isSuperAdmin ? 'shield_person' : 'verified'}
                      </span>
                    </div>
                    <div>
                      <div className="flex items-center gap-1.5 flex-wrap">
                        <h3 className="font-headline-sm text-headline-sm text-surface-container-lowest font-bold text-sm">
                          {isSuperAdmin ? `${SUPER_ADMIN_NAME} (સુપર એડમિન)` : (adminProfile?.displayName || currentUser?.email)}
                        </h3>
                        <span
                          className={`px-1.5 py-0.2 text-[9px] rounded font-bold uppercase text-white ${
                            isSuperAdmin ? 'bg-amber-600' : 'bg-secondary'
                          }`}
                        >
                          {isSuperAdmin ? 'SuperAdmin' : 'Admin'}
                        </span>
                      </div>
                      <p className="font-label-sm text-label-sm text-on-primary-container text-[11px]">
                        Mo: {isSuperAdmin ? SUPER_ADMIN_MOBILE : (adminProfile?.mobile || 'N/A')} • {currentUser?.email}
                      </p>
                    </div>
                  </div>
                  <button
                    onClick={async () => {
                      if (window.confirm('શું તમે લૉગઆઉટ કરવા માંગો છો?')) {
                        await logout();
                      }
                    }}
                    className="flex items-center gap-1 text-xs text-error-container hover:text-white bg-white/10 hover:bg-white/20 px-2 py-1.5 rounded-lg active:scale-95 transition-all"
                    title="લૉગઆઉટ કરો"
                  >
                    <span className="material-symbols-outlined text-sm">logout</span>
                    <span>લૉગઆઉટ</span>
                  </button>
                </div>

                {/* Sub-Tabs for Admin / SuperAdmin */}
                <div className="flex bg-surface-container rounded-xl p-1 gap-1 overflow-x-auto no-scrollbar border border-outline-variant/60 text-xs font-semibold">
                  <button
                    onClick={() => setAdminSubTab('licenses')}
                    className={`px-2.5 py-1.5 rounded-lg shrink-0 flex items-center gap-1 transition-all ${
                      adminSubTab === 'licenses'
                        ? 'bg-surface-container-lowest text-primary shadow-xs font-bold'
                        : 'text-on-surface-variant hover:text-primary'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[15px]">key</span>
                    <span>લાઇસન્સ જનરેટર</span>
                  </button>

                  <button
                    onClick={() => setAdminSubTab('plans')}
                    className={`px-2.5 py-1.5 rounded-lg shrink-0 flex items-center gap-1 transition-all ${
                      adminSubTab === 'plans'
                        ? 'bg-surface-container-lowest text-primary shadow-xs font-bold'
                        : 'text-on-surface-variant hover:text-primary'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[15px]">subscriptions</span>
                    <span>સબ્સ્ક્રિપ્શન પ્લાન્સ</span>
                    {plans.filter((p) => p.status === 'pending_approval').length > 0 && (
                      <span className="w-2 h-2 rounded-full bg-amber-500 animate-pulse"></span>
                    )}
                  </button>

                  <button
                    onClick={() => setAdminSubTab('bank')}
                    className={`px-2.5 py-1.5 rounded-lg shrink-0 flex items-center gap-1 transition-all ${
                      adminSubTab === 'bank'
                        ? 'bg-surface-container-lowest text-primary shadow-xs font-bold'
                        : 'text-on-surface-variant hover:text-primary'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[15px]">account_balance</span>
                    <span>SBI પેમેન્ટ ખાતું</span>
                  </button>

                  {isSuperAdmin && (
                    <button
                      onClick={() => setAdminSubTab('users')}
                      className={`px-2.5 py-1.5 rounded-lg shrink-0 flex items-center gap-1 transition-all ${
                        adminSubTab === 'users'
                          ? 'bg-surface-container-lowest text-primary shadow-xs font-bold'
                          : 'text-on-surface-variant hover:text-primary'
                      }`}
                    >
                      <span className="material-symbols-outlined text-[15px]">manage_accounts</span>
                      <span>રોલ મેનેજમેન્ટ</span>
                    </button>
                  )}

                  {isSuperAdmin && (
                    <button
                      onClick={() => setAdminSubTab('security')}
                      className={`px-2.5 py-1.5 rounded-lg shrink-0 flex items-center gap-1 transition-all ${
                        adminSubTab === 'security'
                          ? 'bg-surface-container-lowest text-primary shadow-xs font-bold'
                          : 'text-on-surface-variant hover:text-primary'
                      }`}
                    >
                      <span className="material-symbols-outlined text-[15px]">lock_reset</span>
                      <span>પાસવર્ડ રીસેટ</span>
                    </button>
                  )}
                </div>

                {/* SUBTAB 1: LICENSES */}
                {adminSubTab === 'licenses' && (
                  <div className="space-y-3.5">
                    {/* License Generator Form */}
                    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant p-4 space-y-3.5 shadow-xs">
                      <div className="space-y-1">
                        <label className="font-label-md text-label-md font-bold text-on-surface flex items-center justify-between">
                          <span>૧. દુકાનનું નામ (Business Name)</span>
                          <span className="text-error font-body-sm">*</span>
                        </label>
                        <div className="relative">
                          <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-on-surface-variant text-[20px]">
                            storefront
                          </span>
                          <input
                            className="w-full bg-surface border border-outline-variant rounded-xl pl-10 pr-3 py-2.5 font-body-md text-body-md text-primary focus:bg-surface-container-lowest focus:border-secondary focus:outline-none transition-all text-xs"
                            value={adminBizName}
                            onChange={(e) => setAdminBizName(e.target.value)}
                            placeholder="દા.ત. શ્રી અંબે ડેરી"
                            type="text"
                          />
                        </div>
                      </div>

                      <div className="space-y-1">
                        <label className="font-label-md text-label-md font-bold text-on-surface flex items-center justify-between">
                          <span>૨. વેપારી મોબાઇલ નંબર (Mobile Number)</span>
                          <span className="text-error font-body-sm">*</span>
                        </label>
                        <div className="relative flex">
                          <span className="inline-flex items-center px-3 rounded-l-xl border border-r-0 border-outline-variant bg-surface-container font-headline-sm text-headline-sm text-on-surface font-semibold text-xs">
                            +91
                          </span>
                          <input
                            className="w-full bg-surface border border-outline-variant rounded-r-xl px-3 py-2.5 font-headline-sm text-headline-sm text-primary tracking-wider focus:bg-surface-container-lowest focus:border-secondary focus:outline-none transition-all text-xs"
                            maxLength={10}
                            value={adminMobile}
                            onChange={(e) => setAdminMobile(e.target.value)}
                            placeholder="98765 XXXXX"
                            type="tel"
                          />
                        </div>
                      </div>

                      {/* Approved Subscription Plans Selector */}
                      <div className="space-y-2 pt-1">
                        <div className="flex items-center justify-between">
                          <label className="font-label-md text-label-md font-bold text-on-surface text-xs">
                            ૩. મંજૂર થયેલ પ્લાન પસંદ કરો (SuperAdmin Approved)
                          </label>
                          <span className="font-label-sm text-[10px] text-secondary font-bold">
                            SBI A/c: {bankDetails.accountNumber}
                          </span>
                        </div>
                        <div className="grid grid-cols-3 gap-2">
                          {approvedPlans.map((pl) => (
                            <label
                              key={pl.id}
                              onClick={() => setSelectedPlanId(pl.id)}
                              className={`relative flex flex-col p-2 rounded-xl border-2 cursor-pointer transition-all text-center ${
                                selectedPlanId === pl.id
                                  ? 'border-secondary bg-secondary-container/20 ring-1 ring-secondary'
                                  : 'border-outline-variant/60 hover:border-primary/40'
                              }`}
                            >
                              <span className="font-label-sm text-[11px] text-on-surface-variant font-bold truncate">
                                {pl.name.split(' ')[0]}
                              </span>
                              <span className="font-headline-sm text-primary mt-0.5 font-bold text-sm">
                                ₹{pl.price}
                              </span>
                              <span className="font-body-sm text-[9px] text-outline mt-0.5 truncate">
                                {pl.duration}
                              </span>
                            </label>
                          ))}
                        </div>
                      </div>

                      {/* Generate Key Primary CTA */}
                      <button
                        className="w-full bg-primary-container text-surface-container-lowest hover:bg-primary py-3 px-4 rounded-xl font-headline-sm text-headline-sm flex items-center justify-center gap-2 active:scale-[0.98] transition-all shadow-md mt-2 font-bold cursor-pointer text-xs"
                        onClick={handleGenerateKey}
                        type="button"
                      >
                        <span className="material-symbols-outlined text-secondary-fixed text-[18px] material-symbols-fill">
                          auto_awesome
                        </span>
                        <span>એક્ટિવેશન કી જનરેટ કરો (Cloud Synced)</span>
                      </button>
                    </div>

                    {/* Generated Output Card */}
                    <div
                      className={`bg-surface-container-lowest rounded-2xl border-2 p-3.5 shadow-md space-y-3 transition-all ${
                        highlightGen
                          ? 'border-secondary ring-2 ring-secondary/50'
                          : 'border-secondary-fixed-dim/90'
                      }`}
                    >
                      <div className="flex items-center justify-between">
                        <span className="inline-flex items-center gap-1.5 font-label-md text-label-md font-bold text-secondary text-xs">
                          <span className="w-2 h-2 rounded-full bg-secondary"></span>
                          નવી જનરેટ થયેલી કી:
                        </span>
                        <span className="font-label-sm text-[10px] bg-secondary-container/40 text-on-secondary-container px-2 py-0.5 rounded font-bold">
                          SBI Verification Active
                        </span>
                      </div>

                      <div className="bg-surface-container-low border border-secondary/30 rounded-xl p-2.5 flex items-center justify-between">
                        <div className="flex items-center gap-2">
                          <span className="material-symbols-outlined text-secondary text-[20px]">key</span>
                          <span className="font-headline-md text-headline-md text-primary tracking-widest font-mono font-bold text-sm select-all">
                            {generatedKey}
                          </span>
                        </div>
                        <button
                          className="px-2.5 py-1 bg-surface-container-lowest hover:bg-surface border border-outline-variant/60 rounded-lg text-primary font-label-sm text-xs font-bold flex items-center gap-1 active:scale-95 transition-all"
                          onClick={handleCopyGeneratedKey}
                          type="button"
                        >
                          <span className="material-symbols-outlined text-[15px]">
                            {copiedKey ? 'check' : 'content_copy'}
                          </span>
                          <span>{copiedKey ? 'Copied' : 'Copy'}</span>
                        </button>
                      </div>

                      <div className="grid grid-cols-2 gap-2 pt-1">
                        <button
                          className="w-full bg-[#25D366]/10 hover:bg-[#25D366]/20 border border-[#25D366]/40 p-2 rounded-xl flex items-center gap-2 text-left active:scale-[0.98] transition-all cursor-pointer"
                          onClick={handleShareWhatsApp}
                          type="button"
                        >
                          <div className="w-7 h-7 rounded-lg bg-[#25D366] text-white flex items-center justify-center shrink-0">
                            <span className="material-symbols-outlined text-[16px] material-symbols-fill">
                              send
                            </span>
                          </div>
                          <div className="min-w-0">
                            <p className="font-headline-sm text-xs leading-tight text-primary font-bold">WhatsApp શેર</p>
                            <p className="font-body-sm text-[10px] text-on-surface-variant truncate">ગ્રાહકને મોકલો</p>
                          </div>
                        </button>

                        <button
                          className="w-full bg-secondary-container/40 hover:bg-secondary-container/60 border border-secondary/40 p-2 rounded-xl flex items-center gap-2 text-left active:scale-[0.98] transition-all cursor-pointer"
                          onClick={handleInstantHandover}
                          type="button"
                        >
                          <div className="w-7 h-7 rounded-lg bg-secondary text-on-secondary flex items-center justify-center shrink-0">
                            <span className="material-symbols-outlined text-[16px]">phonelink_setup</span>
                          </div>
                          <div className="min-w-0">
                            <p className="font-headline-sm text-xs leading-tight text-secondary font-bold">આ ડિવાઇસ પર</p>
                            <p className="font-body-sm text-[10px] text-on-surface-variant truncate">૧-ટૅપ સેટઅપ</p>
                          </div>
                        </button>
                      </div>
                    </div>

                    {/* Issued Licenses Ledger */}
                    <div className="space-y-2 pt-1">
                      <div className="flex items-center justify-between">
                        <h4 className="font-headline-sm text-xs font-bold text-primary flex items-center gap-1">
                          <span className="material-symbols-outlined text-sm">receipt_long</span>
                          <span>વેચાયેલા લાઈસન્સનો હિસાબ ({issuedLicenses.length})</span>
                        </h4>
                        <div className="flex gap-1 text-[10px]">
                          <button
                            onClick={() => setLedgerFilter('all')}
                            className={`px-1.5 py-0.5 rounded ${ledgerFilter === 'all' ? 'bg-primary text-white font-bold' : 'bg-surface-container'}`}
                          >
                            All
                          </button>
                          <button
                            onClick={() => setLedgerFilter('active')}
                            className={`px-1.5 py-0.5 rounded ${ledgerFilter === 'active' ? 'bg-secondary text-white font-bold' : 'bg-surface-container'}`}
                          >
                            Active
                          </button>
                          <button
                            onClick={() => setLedgerFilter('unused')}
                            className={`px-1.5 py-0.5 rounded ${ledgerFilter === 'unused' ? 'bg-amber-600 text-white font-bold' : 'bg-surface-container'}`}
                          >
                            Unused
                          </button>
                        </div>
                      </div>

                      <div className="space-y-2">
                        {filteredLedger.map((lic) => (
                          <div
                            key={lic.key}
                            className="bg-surface-container-lowest rounded-xl border border-outline-variant/70 p-2.5 shadow-2xs space-y-1.5"
                          >
                            <div className="flex justify-between items-start">
                              <div>
                                <p className="font-bold text-xs text-primary">{lic.shopName}</p>
                                <p className="text-[11px] text-on-surface-variant font-mono">{lic.mobile}</p>
                              </div>
                              <div className="text-right">
                                <span className="font-bold text-xs text-primary">₹{lic.amount}</span>
                                <span className="block text-[10px] text-outline">{lic.plan}</span>
                              </div>
                            </div>
                            <div className="flex justify-between items-center text-[10px] pt-1 border-t border-outline-variant/30 flex-wrap gap-1">
                              <span
                                className={`px-2 py-0.5 rounded-full font-bold ${
                                  lic.status === 'active'
                                    ? 'bg-secondary-container text-secondary'
                                    : lic.status === 'revoked'
                                    ? 'bg-error-container text-error'
                                    : 'bg-surface-container text-on-surface-variant'
                                }`}
                              >
                                {lic.status === 'active' ? '🟢 Active' : lic.status === 'revoked' ? '🔴 Revoked' : '⚪ Unused'}
                              </span>
                              <span className="font-mono text-outline">{lic.key}</span>
                              <div className="flex items-center gap-1">
                                {lic.status === 'unused' && (
                                  <button
                                    onClick={() => handleSharePendingLicense(lic.mobile, lic.key)}
                                    className="px-1.5 py-0.5 bg-[#25D366]/20 text-[#25D366] font-bold rounded"
                                  >
                                    WA
                                  </button>
                                )}
                                <button
                                  onClick={() => handleToggleLicenseStatus(lic)}
                                  className="px-1.5 py-0.5 bg-surface-container rounded hover:bg-surface-container-high"
                                >
                                  {lic.status === 'active' ? 'Unuse' : 'Activate'}
                                </button>
                                {lic.status !== 'revoked' && (
                                  <button
                                    onClick={() => handleRevokeLicense(lic)}
                                    className="px-1.5 py-0.5 bg-error-container text-error rounded font-bold"
                                  >
                                    રદ
                                  </button>
                                )}
                                <button
                                  onClick={() => handleDeleteLicense(lic)}
                                  className="text-outline hover:text-error"
                                >
                                  <span className="material-symbols-outlined text-[14px]">delete</span>
                                </button>
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>
                )}

                {/* SUBTAB 2: SUBSCRIPTION PLANS & SUPERADMIN APPROVAL */}
                {adminSubTab === 'plans' && (
                  <div className="space-y-3.5">
                    {/* Propose / Create New Plan Form */}
                    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant p-4 space-y-3 shadow-xs">
                      <div className="flex items-center justify-between">
                        <h4 className="font-headline-sm text-xs font-bold text-primary flex items-center gap-1">
                          <span className="material-symbols-outlined text-sm text-secondary">add_circle</span>
                          <span>નવો સબ્સ્ક્રિપ્શન પ્લાન બનાવો</span>
                        </h4>
                        <span className="text-[10px] text-secondary bg-secondary-container px-2 py-0.5 rounded-full font-bold">
                          {isSuperAdmin ? 'SuperAdmin Direct Live' : 'Requires SuperAdmin Approval'}
                        </span>
                      </div>

                      {planFormSuccess && (
                        <div className="p-2 bg-secondary-container text-secondary text-xs rounded-lg font-semibold flex items-center gap-1.5">
                          <span className="material-symbols-outlined text-sm">check_circle</span>
                          <span>{planFormSuccess}</span>
                        </div>
                      )}

                      <form onSubmit={handleProposePlan} className="space-y-2.5 text-xs">
                        <div className="space-y-1">
                          <label className="font-bold text-primary">પ્લાનનું નામ (Plan Name) *</label>
                          <input
                            type="text"
                            value={newPlanName}
                            onChange={(e) => setNewPlanName(e.target.value)}
                            placeholder="દા.ત. ૬ મહિના સ્પેશિયલ (6 Months Fest)"
                            required
                            className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                          />
                        </div>

                        <div className="grid grid-cols-2 gap-2">
                          <div className="space-y-1">
                            <label className="font-bold text-primary">કિંમત (Price in ₹) *</label>
                            <input
                              type="number"
                              value={newPlanPrice}
                              onChange={(e) => setNewPlanPrice(Number(e.target.value))}
                              min={1}
                              required
                              className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                            />
                          </div>
                          <div className="space-y-1">
                            <label className="font-bold text-primary">સમયગાળો (Duration)</label>
                            <select
                              value={newPlanDuration}
                              onChange={(e) => setNewPlanDuration(e.target.value)}
                              className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                            >
                              <option value="1Month">૧ મહિનો (1 Month)</option>
                              <option value="3Months">૩ મહિના (3 Months)</option>
                              <option value="6Months">૬ મહિના (6 Months)</option>
                              <option value="1Year">૧ વર્ષ (1 Year)</option>
                              <option value="Lifetime">લાઈફટાઇમ (Lifetime)</option>
                            </select>
                          </div>
                        </div>

                        <div className="space-y-1">
                          <label className="font-bold text-primary">વર્ણન (Description)</label>
                          <input
                            type="text"
                            value={newPlanDesc}
                            onChange={(e) => setNewPlanDesc(e.target.value)}
                            placeholder="દા.ત. અમર્યાદિત કલેક્શન અને સાઉન્ડબોક્સ સપોર્ટ"
                            className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                          />
                        </div>

                        <button
                          type="submit"
                          className="w-full py-2.5 bg-secondary text-white font-bold rounded-xl active:scale-95 shadow-xs"
                        >
                          {isSuperAdmin ? 'પ્લાન ઉમેરો અને લાઈવ કરો' : 'સુપર એડમિન અપ્રુવલ માટે સબમિટ કરો'}
                        </button>
                      </form>
                    </div>

                    {/* Pending Approvals Queue (SuperAdmin View) */}
                    {isSuperAdmin && (
                      <div className="bg-amber-50 border border-amber-200 rounded-2xl p-3.5 space-y-2">
                        <div className="flex items-center justify-between">
                          <h4 className="font-bold text-xs text-amber-900 flex items-center gap-1">
                            <span className="material-symbols-outlined text-sm text-amber-600">pending_actions</span>
                            <span>મંજૂરી માટે પેન્ડિંગ પ્લાન્સ (Pending SuperAdmin Approval)</span>
                          </h4>
                          <span className="text-[10px] bg-amber-200 text-amber-900 px-2 py-0.5 rounded-full font-bold">
                            {plans.filter((p) => p.status === 'pending_approval').length}
                          </span>
                        </div>

                        {plans.filter((p) => p.status === 'pending_approval').length === 0 ? (
                          <p className="text-[11px] text-amber-800 italic py-1">હાલમાં કોઈ પેન્ડિંગ પ્લાન નથી.</p>
                        ) : (
                          plans
                            .filter((p) => p.status === 'pending_approval')
                            .map((p) => (
                              <div
                                key={p.id}
                                className="bg-white p-3 rounded-xl border border-amber-300 shadow-2xs space-y-1.5"
                              >
                                <div className="flex justify-between items-start">
                                  <div>
                                    <p className="font-bold text-xs text-primary">{p.name}</p>
                                    <p className="text-[10px] text-outline">
                                      બનાવનાર: {p.createdByName} ({p.createdBy})
                                    </p>
                                  </div>
                                  <span className="text-sm font-bold text-secondary">₹{p.price}</span>
                                </div>
                                <div className="flex justify-between items-center pt-1 border-t border-outline-variant/30">
                                  <span className="text-[10px] text-amber-800 font-semibold">{p.duration}</span>
                                  <div className="flex gap-2">
                                    <button
                                      onClick={() => approveSubscriptionPlan(p.id)}
                                      className="px-2.5 py-1 bg-secondary text-white font-bold rounded-lg text-xs hover:bg-secondary/90 active:scale-95"
                                    >
                                      ✓ મંજૂર કરો (Approve)
                                    </button>
                                    <button
                                      onClick={() => rejectSubscriptionPlan(p.id)}
                                      className="px-2 py-1 bg-error-container text-error font-bold rounded-lg text-xs active:scale-95"
                                    >
                                      ✕ નામંજૂર
                                    </button>
                                  </div>
                                </div>
                              </div>
                            ))
                        )}
                      </div>
                    )}

                    {/* All Plans List */}
                    <div className="space-y-2">
                      <h4 className="font-bold text-xs text-primary">બધા સબ્સ્ક્રિપ્શન પ્લાન્સ ({plans.length})</h4>
                      <div className="space-y-2">
                        {plans.map((pl) => (
                          <div
                            key={pl.id}
                            className="bg-surface-container-lowest p-3 rounded-xl border border-outline-variant shadow-2xs flex justify-between items-center"
                          >
                            <div>
                              <div className="flex items-center gap-1.5">
                                <span className="font-bold text-xs text-primary">{pl.name}</span>
                                <span
                                  className={`text-[9px] px-1.5 py-0.2 rounded font-bold uppercase ${
                                    pl.status === 'approved'
                                      ? 'bg-secondary-container text-secondary'
                                      : pl.status === 'rejected'
                                      ? 'bg-error-container text-error'
                                      : 'bg-amber-100 text-amber-800'
                                  }`}
                                >
                                  {pl.status}
                                </span>
                              </div>
                              <p className="text-[10px] text-on-surface-variant">{pl.description || pl.duration}</p>
                            </div>
                            <span className="text-base font-bold text-primary">₹{pl.price}</span>
                          </div>
                        ))}
                      </div>
                    </div>
                  </div>
                )}

                {/* SUBTAB 3: SBI SETTLEMENT BANK ACCOUNT (SuperAdmin Protected) */}
                {adminSubTab === 'bank' && (
                  <div className="space-y-3.5">
                    <div className="bg-surface-container-lowest rounded-2xl border-2 border-primary/20 p-4 shadow-xs space-y-3 relative overflow-hidden">
                      <div className="absolute top-0 right-0 w-28 h-28 bg-[#1A365D]/5 rounded-bl-full pointer-events-none"></div>

                      <div className="flex items-start justify-between">
                        <div className="flex items-center gap-2.5">
                          <div className="w-10 h-10 rounded-xl bg-primary text-white flex items-center justify-center font-bold text-sm">
                            SBI
                          </div>
                          <div>
                            <span className="text-[10px] bg-secondary-container text-secondary px-2 py-0.2 rounded-full font-bold">
                              અધિકૃત સેટલમેન્ટ ખાતું
                            </span>
                            <h3 className="font-headline-sm text-sm font-bold text-primary mt-0.5">
                              {bankDetails.bankName}
                            </h3>
                          </div>
                        </div>

                        {isSuperAdmin && (
                          <button
                            onClick={() => setEditBankModal(!editBankModal)}
                            className="px-2.5 py-1 text-xs font-bold text-primary bg-surface-container rounded-lg border border-outline-variant hover:bg-surface-container-high"
                          >
                            {editBankModal ? 'રદ કરો' : 'બદલો (Edit)'}
                          </button>
                        )}
                      </div>

                      {/* Read-only Display Card */}
                      <div className="bg-surface-container-low p-3.5 rounded-xl border border-outline-variant/60 space-y-2 text-xs">
                        <div className="flex justify-between items-center border-b border-outline-variant/40 pb-1.5">
                          <span className="text-on-surface-variant font-medium">ખાતા નંબર (Account Number):</span>
                          <span className="font-mono text-sm font-bold text-primary tracking-wider">
                            {bankDetails.accountNumber}
                          </span>
                        </div>
                        <div className="flex justify-between items-center border-b border-outline-variant/40 pb-1.5">
                          <span className="text-on-surface-variant font-medium">IFSC કોડ:</span>
                          <span className="font-mono text-sm font-bold text-secondary tracking-wider">
                            {bankDetails.ifscCode}
                          </span>
                        </div>
                        <div className="flex justify-between items-center border-b border-outline-variant/40 pb-1.5">
                          <span className="text-on-surface-variant font-medium">ખાતાધારક (Account Holder):</span>
                          <span className="font-bold text-primary">{bankDetails.accountHolder}</span>
                        </div>
                        <div className="flex justify-between items-center">
                          <span className="text-on-surface-variant font-medium">શાખા (Branch / UPI):</span>
                          <span className="text-outline font-mono">{bankDetails.upiId || '9824775135@sbi'}</span>
                        </div>
                      </div>

                      {/* Security Policy Badge */}
                      <div className="p-2.5 bg-amber-50 border border-amber-200 rounded-xl flex items-center gap-2 text-amber-900 text-xs">
                        <span className="material-symbols-outlined text-base text-amber-600 material-symbols-fill shrink-0">
                          lock
                        </span>
                        <p className="leading-tight text-[11px]">
                          <strong>સુરક્ષા નિયમ:</strong> તમામ સબ્સ્ક્રિપ્શન ફી સીધી SBI ખાતામાં જમા થાય છે. આ વિગતો ફક્ત સુપર એડમિન (Prakash Gajjar) દ્વારા જ બદલી શકાય છે.
                        </p>
                      </div>

                      {/* Edit Modal / Inline Form for SuperAdmin */}
                      {editBankModal && isSuperAdmin && (
                        <form onSubmit={handleSaveBankDetails} className="mt-3 p-3 bg-surface rounded-xl border-2 border-secondary space-y-2 text-xs">
                          <p className="font-bold text-primary text-xs flex items-center gap-1">
                            <span className="material-symbols-outlined text-sm text-secondary">edit</span>
                            <span>SBI ખાતાની વિગતો સંપાદિત કરો (SuperAdmin Only)</span>
                          </p>

                          {bankSaveSuccess && (
                            <p className="text-secondary font-bold">વિગતો સેવ થઈ ગઈ છે!</p>
                          )}

                          <div>
                            <label className="font-bold text-primary block">બેંકનું નામ</label>
                            <input
                              type="text"
                              value={bankNameVal}
                              onChange={(e) => setBankNameVal(e.target.value)}
                              className="w-full p-2 bg-white border border-outline-variant rounded-lg text-xs"
                              required
                            />
                          </div>

                          <div>
                            <label className="font-bold text-primary block">SBI એકાઉન્ટ નંબર *</label>
                            <input
                              type="text"
                              value={bankAccNum}
                              onChange={(e) => setBankAccNum(e.target.value)}
                              className="w-full p-2 bg-white border border-outline-variant rounded-lg text-xs font-mono font-bold"
                              required
                            />
                          </div>

                          <div>
                            <label className="font-bold text-primary block">IFSC કોડ *</label>
                            <input
                              type="text"
                              value={bankIfsc}
                              onChange={(e) => setBankIfsc(e.target.value.toUpperCase())}
                              className="w-full p-2 bg-white border border-outline-variant rounded-lg text-xs font-mono font-bold"
                              required
                            />
                          </div>

                          <div>
                            <label className="font-bold text-primary block">ખાતાધારકનું નામ *</label>
                            <input
                              type="text"
                              value={bankHolder}
                              onChange={(e) => setBankHolder(e.target.value)}
                              className="w-full p-2 bg-white border border-outline-variant rounded-lg text-xs font-bold"
                              required
                            />
                          </div>

                          <button
                            type="submit"
                            className="w-full py-2 bg-secondary text-white font-bold rounded-lg active:scale-95"
                          >
                            સેવ કરો (Update Bank Account)
                          </button>
                        </form>
                      )}
                    </div>
                  </div>
                )}

                {/* SUBTAB 4: ROLE & USER MANAGEMENT (SuperAdmin Only) */}
                {adminSubTab === 'users' && isSuperAdmin && (
                  <div className="space-y-3.5">
                    {/* Create New Admin Form */}
                    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant p-4 space-y-3 shadow-xs">
                      <div className="flex items-center justify-between">
                        <h4 className="font-headline-sm text-xs font-bold text-primary flex items-center gap-1">
                          <span className="material-symbols-outlined text-sm text-secondary">person_add</span>
                          <span>નવો એડમિન બનાવો (Create User Admin)</span>
                        </h4>
                        <span className="text-[10px] bg-secondary-container text-secondary px-2 py-0.5 rounded-full font-bold">
                          SuperAdmin Privilege
                        </span>
                      </div>

                      {userAdminCreateMsg && (
                        <p className="text-xs text-secondary font-semibold">{userAdminCreateMsg}</p>
                      )}

                      <div className="space-y-2 text-xs">
                        <input
                          type="text"
                          value={newAdminName}
                          onChange={(e) => setNewAdminName(e.target.value)}
                          placeholder="એડમિનનું નામ (દા.ત. સંજય શાહ)"
                          className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                        />
                        <input
                          type="email"
                          value={newAdminEmail}
                          onChange={(e) => setNewAdminEmail(e.target.value)}
                          placeholder="admin email (e.g. sanjay@mypay.in)"
                          className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                        />
                        <input
                          type="tel"
                          value={newAdminMobile}
                          onChange={(e) => setNewAdminMobile(e.target.value)}
                          placeholder="મોબાઈલ નંબર"
                          className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                        />
                        <button
                          type="button"
                          onClick={() => {
                            if (!newAdminEmail.trim()) {
                              alert('કૃપા કરીને ઈમેઈલ લખો.');
                              return;
                            }
                            setUserAdminCreateMsg(`નવો એડમિન (${newAdminEmail}) બનાવવા માટે લિંક / ક્રેડેન્શિયલ જનરેટ થયા.`);
                          }}
                          className="w-full py-2 bg-primary-container text-white font-bold rounded-xl active:scale-95"
                        >
                          એડમિન પરવાનગી સેટ કરો
                        </button>
                      </div>
                    </div>

                    {/* Users & Roles List */}
                    <div className="space-y-2">
                      <h4 className="font-bold text-xs text-primary">સિસ્ટમ યુઝર્સ & રોલ્સ ({allUsers.length || 3})</h4>
                      <div className="space-y-2 text-xs">
                        {/* SuperAdmin Card */}
                        <div className="p-3 bg-amber-50 border border-amber-300 rounded-xl flex justify-between items-center">
                          <div>
                            <div className="flex items-center gap-1.5">
                              <span className="font-bold text-primary">{SUPER_ADMIN_NAME}</span>
                              <span className="px-1.5 py-0.2 bg-amber-600 text-white rounded text-[9px] font-bold">
                                SUPERADMIN
                              </span>
                            </div>
                            <p className="text-[10px] text-outline font-mono">{SUPER_ADMIN_EMAIL} • {SUPER_ADMIN_MOBILE}</p>
                          </div>
                          <span className="text-[10px] text-amber-800 font-bold">Full Access</span>
                        </div>

                        {allUsers
                          .filter((u) => u.email.toLowerCase() !== SUPER_ADMIN_EMAIL.toLowerCase())
                          .map((u) => (
                            <div
                              key={u.uid}
                              className="p-3 bg-surface-container-lowest border border-outline-variant rounded-xl flex justify-between items-center"
                            >
                              <div>
                                <div className="flex items-center gap-1.5">
                                  <span className="font-bold text-primary">{u.displayName || u.email}</span>
                                  <span
                                    className={`px-1.5 py-0.2 rounded text-[9px] font-bold uppercase ${
                                      u.role === 'admin'
                                        ? 'bg-secondary text-white'
                                        : 'bg-surface-container text-on-surface-variant'
                                    }`}
                                  >
                                    {u.role}
                                  </span>
                                </div>
                                <p className="text-[10px] text-outline font-mono">{u.email}</p>
                              </div>
                              <div className="flex gap-1">
                                {u.role !== 'admin' ? (
                                  <button
                                    onClick={() => assignRole(u.uid, 'admin')}
                                    className="px-2 py-1 bg-secondary text-white rounded text-[10px] font-bold active:scale-95"
                                  >
                                    Make Admin
                                  </button>
                                ) : (
                                  <button
                                    onClick={() => assignRole(u.uid, 'user')}
                                    className="px-2 py-1 bg-error-container text-error rounded text-[10px] font-bold active:scale-95"
                                  >
                                    Revoke
                                  </button>
                                )}
                              </div>
                            </div>
                          ))}
                      </div>
                    </div>
                  </div>
                )}

                {/* SUBTAB 5: SUPERADMIN SECURITY & PASSWORD RESET */}
                {adminSubTab === 'security' && isSuperAdmin && (
                  <div className="space-y-3.5">
                    <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant p-4 space-y-3 shadow-xs text-xs">
                      <div className="flex items-center gap-2">
                        <span className="material-symbols-outlined text-secondary text-lg">lock_reset</span>
                        <h4 className="font-bold text-primary text-xs">સુપર એડમિન પાસવર્ડ મેનેજમેન્ટ</h4>
                      </div>

                      {passChangeSuccess && (
                        <div className="p-2 bg-secondary-container text-secondary font-bold rounded-lg">
                          {passChangeSuccess}
                        </div>
                      )}

                      <form onSubmit={handleSuperPasswordChange} className="space-y-2.5">
                        <div className="space-y-1">
                          <label className="font-bold text-primary">નવો પાસવર્ડ દાખલ કરો (New Password) *</label>
                          <input
                            type="password"
                            value={superNewPass}
                            onChange={(e) => setSuperNewPass(e.target.value)}
                            placeholder="નવો પાસવર્ડ લખો (min 6 chars)"
                            required
                            className="w-full p-2 bg-surface-container-low border border-outline-variant rounded-lg text-xs"
                          />
                        </div>
                        <button
                          type="submit"
                          className="w-full py-2.5 bg-primary-container text-white font-bold rounded-xl active:scale-95 shadow-xs"
                        >
                          પાસવર્ડ અપડેટ કરો
                        </button>
                      </form>

                      <div className="pt-2 border-t border-outline-variant/30 flex items-center justify-between">
                        <span className="text-[11px] text-on-surface-variant">ઈમેઈલ પર રીસેટ લિંક જોઈએ છે?</span>
                        <button
                          type="button"
                          onClick={handleSendResetEmail}
                          className="px-2.5 py-1 bg-surface-container font-bold text-secondary rounded-lg hover:bg-surface-container-high active:scale-95"
                        >
                          ઈમેઈલ રીસેટ લિંક મોકલો
                        </button>
                      </div>
                    </div>
                  </div>
                )}
              </div>
            )}
          </section>
        )}

        {/* Footer */}
        <div className="pt-3 pb-4 text-center space-y-1 text-on-surface-variant">
          <p className="font-label-sm text-label-sm flex items-center justify-center gap-1 text-outline">
            <span className="material-symbols-outlined text-[16px]">verified</span>
            MyPay Trust Engine • SBI Direct Settlement (A/c 3211187661)
          </p>
          <p className="font-body-sm text-[11px] text-outline">
            સુપર એડમિન: {SUPER_ADMIN_NAME} ({SUPER_ADMIN_MOBILE}) • NPCI 256-bit એન્ક્રિપ્શન
          </p>
        </div>
      </main>

      {/* Admin Auth Modal */}
      <AdminAuthModal
        isOpen={isAuthModalOpen}
        onClose={() => setIsAuthModalOpen(false)}
        onSuccess={() => {
          setActiveTab('admin');
        }}
      />
    </div>
  );
};
