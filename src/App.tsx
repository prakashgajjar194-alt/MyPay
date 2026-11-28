import React, { useState, useEffect } from 'react';
import {
  collection,
  onSnapshot,
  addDoc,
  serverTimestamp,
} from 'firebase/firestore';
import { db } from './services/firebase';
import {
  AuthProvider,
  useAuth,
  SUPER_ADMIN_NAME,
  SUPER_ADMIN_MOBILE,
} from './context/AuthContext';
import { LanguageProvider, useLanguage } from './context/LanguageContext';
import { LanguageModal } from './components/LanguageModal';
import { Header } from './components/Header';
import { BottomNav, NavTab } from './components/BottomNav';
import { QuickCollectScreen } from './components/QuickCollectScreen';
import { CustomerQRScreen } from './components/CustomerQRScreen';
import { InventoryScreen } from './components/InventoryScreen';
import { LedgerScreen } from './components/LedgerScreen';
import { PlansScreen } from './components/PlansScreen';
import { MerchantSetupScreen } from './components/MerchantSetupScreen';
import { LicenseConsoleScreen } from './components/LicenseConsoleScreen';
import { SoundboxBanner } from './components/SoundboxBanner';
import { AdminAuthModal } from './components/AdminAuthModal';
import { MerchantConfig, Transaction, InventoryItem } from './types';
import { speakPaymentAnnouncement, playSoundboxChime } from './utils/audio';

const STORAGE_KEY_CONFIG = 'vyapar_trust_config_v1';
const STORAGE_KEY_TX = 'vyapar_trust_transactions_v1';

const DEFAULT_CONFIG: MerchantConfig = {
  shopName: 'શ્રી ગણેશ પ્રોવિઝન',
  ownerName: 'રાજેશભાઈ પટેલ',
  category: 'કરિયાણું / જનરલ સ્ટોર (Grocery & General Store)',
  storeType: 'grocery',
  language: 'gu',
  upiId: 'shreeganesh@okaxis',
  soundboxEnabled: true,
  licenseKey: '',
  isLicensed: false,
  licenseTier: 'trial',
  licenseExpiry: '7 દિવસ બાકી',
  trialDaysLeft: 7,
};

const INITIAL_TRANSACTIONS: Transaction[] = [
  {
    id: 'tx-1',
    customerName: 'રમેશભાઈ પટેલ',
    upiRef: '402918',
    time: '11:42 AM',
    date: new Date().toISOString().slice(0, 10),
    amount: 450,
    status: 'success',
    announced: true,
    app: 'Other',
  },
  {
    id: 'tx-2',
    customerName: 'Google Pay User',
    upiRef: '402891',
    time: '11:15 AM',
    date: new Date().toISOString().slice(0, 10),
    amount: 1200,
    status: 'success',
    announced: true,
    app: 'GPay',
  },
  {
    id: 'tx-3',
    customerName: 'કિરણ સ્ટોર્સ કસ્ટમર',
    upiRef: '402650',
    time: '10:50 AM',
    date: new Date().toISOString().slice(0, 10),
    amount: 350,
    status: 'success',
    announced: true,
    app: 'Other',
  },
  {
    id: 'tx-4',
    customerName: 'PhonePe Transaction',
    upiRef: '402104',
    time: '10:20 AM',
    date: new Date().toISOString().slice(0, 10),
    amount: 85,
    status: 'success',
    announced: true,
    app: 'PhonePe',
  },
  {
    id: 'tx-5',
    customerName: 'ભાવેશભાઈ શાહ',
    upiRef: '401980',
    time: '09:40 AM',
    date: new Date().toISOString().slice(0, 10),
    amount: 6365,
    status: 'success',
    announced: true,
    app: 'BHIM',
  },
];

function MainContent() {
  const { isSuperAdmin, isAdmin, adminProfile, currentUser, logout, bankDetails } = useAuth();
  const { language } = useLanguage();

  const [config, setConfig] = useState<MerchantConfig>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY_CONFIG);
      return saved ? { ...DEFAULT_CONFIG, ...JSON.parse(saved) } : DEFAULT_CONFIG;
    } catch {
      return DEFAULT_CONFIG;
    }
  });

  const [transactions, setTransactions] = useState<Transaction[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY_TX);
      return saved ? JSON.parse(saved) : INITIAL_TRANSACTIONS;
    } catch {
      return INITIAL_TRANSACTIONS;
    }
  });

  const [activeTab, setActiveTab] = useState<NavTab>('home');
  const [activeView, setActiveView] = useState<'main' | 'dedicated_qr'>('main');
  const [qrAmount, setQrAmount] = useState<number>(450);
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);

  // STRICT ACCESS CONTROL: If on 'admin' tab without admin credentials, redirect to 'home' immediately
  useEffect(() => {
    if (activeTab === 'admin' && !isSuperAdmin && !isAdmin) {
      setActiveTab('home');
    }
  }, [activeTab, isSuperAdmin, isAdmin]);

  const [banner, setBanner] = useState<{
    visible: boolean;
    title: string;
    message: string;
  }>({
    visible: false,
    title: '',
    message: '',
  });

  // Save config changes locally
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY_CONFIG, JSON.stringify(config));
    } catch {}
  }, [config]);

  // Save transactions changes locally
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY_TX, JSON.stringify(transactions));
    } catch {}
  }, [transactions]);

  // Real-time synchronization of transactions from Cloud Firestore
  useEffect(() => {
    try {
      const colRef = collection(db, 'transactions');
      const unsubscribe = onSnapshot(
        colRef,
        (snapshot) => {
          if (!snapshot.empty) {
            const list: Transaction[] = [];
            snapshot.forEach((d) => {
              const data = d.data();
              list.push({
                id: d.id,
                customerName: data.customerName || 'ગ્રાહક',
                upiRef: data.upiRef || '400000',
                time: data.time || '12:00 PM',
                date: data.date || new Date().toISOString().slice(0, 10),
                amount: data.amount || 0,
                status: data.status || 'success',
                announced: data.announced ?? true,
                app: data.app || 'Other',
                items: data.items,
              });
            });
            list.sort((a, b) => b.time.localeCompare(a.time));
            setTransactions(list);
          }
        },
        (error) => {
          console.warn('Firestore transactions stream note:', error.message);
        }
      );
      return () => unsubscribe();
    } catch (e) {
      console.warn('Could not initialize firestore transactions listener:', e);
    }
  }, []);

  const handleToggleSoundbox = () => {
    const nextState = !config.soundboxEnabled;
    setConfig((prev) => ({ ...prev, soundboxEnabled: nextState }));
    if (nextState) {
      playSoundboxChime();
      showSoundboxBanner('સાઉન્ડબોક્સ કનેક્ટ થયું', 'ઓડિયો ઘોષણાઓ સક્રિય છે.');
    } else {
      showSoundboxBanner('સાઉન્ડબોક્સ મ્યૂટ', 'ઓડિયો ઘોષણાઓ બંધ છે.');
    }
  };

  const showSoundboxBanner = (title: string, message: string) => {
    setBanner({ visible: true, title, message });
    setTimeout(() => {
      setBanner((prev) => ({ ...prev, visible: false }));
    }, 4500);
  };

  const handlePaymentReceived = async (
    amount: number,
    customerName: string = 'કાઉન્ટર કસ્ટમર',
    items?: Array<{ id?: string; name: string; qty: number; price: number }>,
    txType: 'sell' | 'buy' = 'sell',
    supplierName?: string
  ) => {
    const now = new Date();
    const timeStr = now.toLocaleTimeString('en-US', {
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
    });
    const refNum = Math.floor(400000 + Math.random() * 99999).toString();

    const newTx: Transaction = {
      id: `tx-${Date.now()}`,
      customerName,
      upiRef: refNum,
      time: timeStr,
      date: now.toISOString().slice(0, 10),
      amount,
      status: 'success',
      announced: txType === 'sell' ? config.soundboxEnabled : false,
      app: 'Other',
      items,
      type: txType,
      supplierName,
    };

    setTransactions((prev) => [newTx, ...prev]);

    // Save to Firestore collection 'transactions'
    try {
      await addDoc(collection(db, 'transactions'), {
        ...newTx,
        timestamp: serverTimestamp(),
      });
    } catch (e) {
      console.warn('Failed to save transaction to Firestore:', e);
    }

    if (txType === 'sell' && config.soundboxEnabled) {
      speakPaymentAnnouncement(config.shopName, amount, language);
      showSoundboxBanner(
        'સાઉન્ડબોક્સ ઓડિયો અનાઉન્સમેન્ટ',
        `"${config.shopName} પર ₹${amount} પ્રાપ્ત થયા!"`
      );
    }
  };

  const handleActivateLicense = (
    key: string,
    tier: '1Month' | '1Year' | 'Lifetime',
    expiryDate: string
  ) => {
    setConfig((prev) => ({
      ...prev,
      licenseKey: key,
      isLicensed: true,
      licenseTier: tier,
      licenseExpiry: expiryDate,
      trialDaysLeft: 0,
    }));
  };

  const handleOpenDedicatedQR = (amount: number) => {
    setQrAmount(amount);
    setActiveView('dedicated_qr');
  };

  // Sell item from Inventory into POS
  const handleSellFromInventory = (item: InventoryItem) => {
    setQrAmount(item.sellingPrice);
    setActiveTab('home');
    showSoundboxBanner(
      'પ્રોડક્ટ ઉમેરાઈ',
      `"${item.name}" POS માં સેટ થઈ (₹${item.sellingPrice})`
    );
  };

  // Admin indicator button for the Header - ONLY SHOWN IN ADMIN LOGIN
  const renderAdminTrigger = () => {
    if (isSuperAdmin) {
      return (
        <button
          onClick={() => setActiveTab('admin')}
          title={`સુપર એડમિન: ${SUPER_ADMIN_NAME} (${SUPER_ADMIN_MOBILE})`}
          className="flex items-center gap-1 bg-amber-600 text-white text-[11px] px-2.5 py-1 rounded-full font-bold shadow-xs active:scale-95 transition-all cursor-pointer"
        >
          <span className="material-symbols-outlined text-[14px] material-symbols-fill">
            shield_person
          </span>
          <span className="hidden sm:inline">SuperAdmin</span>
          <span className="sm:hidden">Super</span>
        </button>
      );
    }

    if (isAdmin) {
      return (
        <button
          onClick={() => setActiveTab('admin')}
          title={`અધિકૃત એડમિન: ${adminProfile?.displayName || currentUser?.email}`}
          className="flex items-center gap-1 bg-secondary text-white text-[11px] px-2.5 py-1 rounded-full font-bold shadow-xs active:scale-95 transition-all cursor-pointer"
        >
          <span className="material-symbols-outlined text-[14px] material-symbols-fill">
            verified_user
          </span>
          <span className="hidden sm:inline">Admin Active</span>
          <span className="sm:hidden">Admin</span>
        </button>
      );
    }

    // STRICT PRIVACY: Merchant login and non-login users NEVER see admin buttons in the header
    return null;
  };

  // View routing: Fullscreen Dedicated Customer QR View
  if (activeView === 'dedicated_qr') {
    return (
      <>
        <CustomerQRScreen
          amount={qrAmount}
          config={config}
          onBack={() => setActiveView('main')}
          onPaymentConfirmed={(amt, name) => handlePaymentReceived(amt, name)}
          onTestSoundbox={() => {
            playSoundboxChime();
            showSoundboxBanner('સાઉન્ડબોક્સ સ્પીકર ટેસ્ટ', 'ધ્વનિ સામાન્ય રીતે કાર્ય કરે છે.');
          }}
        />
        <SoundboxBanner
          visible={banner.visible}
          title={banner.title}
          message={banner.message}
          onDismiss={() => setBanner((prev) => ({ ...prev, visible: false }))}
        />
        <AdminAuthModal
          isOpen={isAuthModalOpen}
          onClose={() => setIsAuthModalOpen(false)}
          onSuccess={() => {}}
        />
        <LanguageModal />
      </>
    );
  }

  const hasAdminAccess = isSuperAdmin || isAdmin;

  return (
    <div className="min-h-screen bg-background text-on-surface flex flex-col font-body-md select-none">
      {/* Dynamic Header for active tab with MyPay Logo and 22 Languages */}
      {activeTab === 'home' && (
        <Header
          shopName={config.shopName}
          categoryLabel={config.category || 'UPI POS'}
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {activeTab === 'inventory' && (
        <Header
          shopName="ઇન્વેન્ટરી & સ્ટોક"
          categoryLabel={`${config.category ? config.category.split(' (')[0] : 'MyPay'} • સ્ટોક`}
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {activeTab === 'history' && (
        <Header
          shopName={config.shopName}
          categoryLabel="હિસ્ટ્રી અને લેજર (Ledger)"
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {activeTab === 'plans' && (
        <Header
          shopName="MyPay Plans & SBI"
          categoryLabel="સત્તાવાર SBI ખાતું: 3211187661"
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {activeTab === 'admin' && hasAdminAccess && (
        <Header
          shopName={isSuperAdmin ? `SuperAdmin: ${SUPER_ADMIN_NAME}` : 'MyPay એડમિન પોર્ટલ'}
          categoryLabel={isSuperAdmin ? 'SBI A/c 3211187661 • Full Control' : 'લાઈસન્સ & પ્લાન્સ મેનેજમેન્ટ'}
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {activeTab === 'settings' && (
        <Header
          shopName={config.shopName}
          categoryLabel="બિઝનેસ સેટિંગ્સ & પ્રોફાઇલ"
          soundboxEnabled={config.soundboxEnabled}
          onToggleSoundbox={handleToggleSoundbox}
          adminTrigger={renderAdminTrigger()}
          onLogoClick={() => !hasAdminAccess && setIsAuthModalOpen(true)}
        />
      )}

      {/* Main Tab Content */}
      <main className="flex-1 flex flex-col">
        {activeTab === 'home' && (
          <QuickCollectScreen
            config={config}
            onOpenLicenseConsole={() => setActiveTab('plans')}
            onOpenDedicatedQR={handleOpenDedicatedQR}
            onPaymentReceived={handlePaymentReceived}
            onNavigateTab={setActiveTab}
          />
        )}

        {activeTab === 'inventory' && (
          <InventoryScreen
            config={config}
            onBack={() => setActiveTab('home')}
            onSellInPOS={handleSellFromInventory}
            onTriggerSoundboxBanner={(msg) =>
              showSoundboxBanner('ઇન્વેન્ટરી નોટિફિકેશન', msg)
            }
          />
        )}

        {activeTab === 'history' && (
          <LedgerScreen
            config={config}
            transactions={transactions}
            onPlayAnnouncement={(tx) => {
              speakPaymentAnnouncement(config.shopName, tx.amount, language);
              showSoundboxBanner(
                'સાઉન્ડબોક્સ અનાઉન્સમેન્ટ પુનરાવર્તન',
                `"${config.shopName} પર ₹${tx.amount} મળ્યા (Ref: ${tx.upiRef})"`
              );
            }}
          />
        )}

        {activeTab === 'plans' && (
          <PlansScreen
            config={config}
            onActivateLicense={handleActivateLicense}
            onOpenAdminPortal={() => {
              if (hasAdminAccess) {
                setActiveTab('admin');
              } else {
                setIsAuthModalOpen(true);
              }
            }}
            onTriggerSoundboxBanner={(msg) =>
              showSoundboxBanner('MyPay સબ્સ્ક્રિપ્શન', msg)
            }
          />
        )}

        {/* Admin Tools: STRICTLY ONLY SHOWN IN ADMIN LOGIN */}
        {activeTab === 'admin' && hasAdminAccess && (
          <div className="pt-14 pb-20">
            <LicenseConsoleScreen
              config={config}
              onActivateLicense={handleActivateLicense}
              onBack={() => setActiveTab('home')}
              onTriggerSoundboxBanner={(msg) =>
                showSoundboxBanner('સાઉન્ડબોક્સ ઓડિયો અનાઉન્સમેન્ટ', msg)
              }
            />
          </div>
        )}

        {activeTab === 'settings' && (
          <div className="pt-16 pb-24">
            {/* Show Admin Profile & SuperAdmin SBI card ONLY when logged in as Admin */}
            {hasAdminAccess && (
              <div className="max-w-md md:max-w-xl mx-auto px-3 md:px-4 pt-2">
                <div
                  className={`p-3.5 rounded-2xl border-2 flex items-center justify-between mb-3 shadow-xs ${
                    isSuperAdmin
                      ? 'bg-amber-50 border-amber-300'
                      : 'bg-secondary/10 border-secondary'
                  }`}
                >
                  <div className="flex items-center gap-2.5">
                    <div
                      className={`w-9 h-9 rounded-xl flex items-center justify-center ${
                        isSuperAdmin ? 'bg-amber-600 text-white' : 'bg-secondary text-white'
                      }`}
                    >
                      <span className="material-symbols-outlined text-[20px] material-symbols-fill">
                        {isSuperAdmin ? 'shield_person' : 'verified_user'}
                      </span>
                    </div>
                    <div>
                      <p className="font-headline-sm text-xs font-bold text-primary">
                        {isSuperAdmin
                          ? `સુપર એડમિન: ${SUPER_ADMIN_NAME}`
                          : `એડમિન રોલ: ${adminProfile?.displayName || currentUser?.email}`}
                      </p>
                      <p className="font-body-sm text-[11px] text-on-surface-variant">
                        {isSuperAdmin
                          ? `Mo: ${SUPER_ADMIN_MOBILE} • SBI સેટિંગ્સ & રોલ કંટ્રોલ`
                          : `ID: ${adminProfile?.adminBadgeId || 'ADM-01'} • લાઈસન્સ પરવાનગી`}
                      </p>
                    </div>
                  </div>
                  <button
                    onClick={() => logout()}
                    className="text-xs text-error font-bold px-2.5 py-1 rounded bg-error-container/40 hover:bg-error-container cursor-pointer"
                  >
                    લૉગઆઉટ
                  </button>
                </div>

                {/* Official SBI Subscription Bank Details Card (SuperAdmin only) */}
                {isSuperAdmin && (
                  <div className="p-3 bg-surface-container-lowest rounded-2xl border border-outline-variant mb-3 shadow-2xs">
                    <div className="flex items-center justify-between mb-1.5">
                      <div className="flex items-center gap-1.5">
                        <span className="w-5 h-5 rounded bg-primary text-white text-[10px] font-bold flex items-center justify-center">
                          SBI
                        </span>
                        <span className="font-bold text-xs text-primary">
                          સબ્સ્ક્રિપ્શન ફી પેમેન્ટ ખાતું (SBI)
                        </span>
                      </div>
                      <span className="text-[9px] bg-amber-100 text-amber-900 border border-amber-300 px-1.5 py-0.2 rounded font-bold">
                        SuperAdmin Only
                      </span>
                    </div>
                    <div className="bg-surface-container-low p-2.5 rounded-xl border border-outline-variant/50 text-xs space-y-1">
                      <div className="flex justify-between font-mono">
                        <span className="text-on-surface-variant font-sans">ખાતા નંબર:</span>
                        <strong className="text-primary tracking-wider">{bankDetails.accountNumber}</strong>
                      </div>
                      <div className="flex justify-between font-mono">
                        <span className="text-on-surface-variant font-sans">IFSC કોડ:</span>
                        <strong className="text-secondary">{bankDetails.ifscCode}</strong>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-on-surface-variant">લાભાર્થી (Holder):</span>
                        <span className="font-semibold text-primary">{bankDetails.accountHolder}</span>
                      </div>
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Standard Merchant Settings Form */}
            <MerchantSetupScreen
              config={config}
              onSaveConfig={(updated) => setConfig((prev) => ({ ...prev, ...updated }))}
              onBack={() => setActiveTab('home')}
              onTestSoundbox={() => {
                playSoundboxChime();
                showSoundboxBanner('સાઉન્ડબોક્સ સ્પીકર ટેસ્ટ', 'ધ્વનિ સામાન્ય રીતે કાર્ય કરે છે.');
              }}
            />

            {/* Admin Login Card in Settings for SuperAdmin / Authorized Staff */}
            {!hasAdminAccess && (
              <div className="max-w-md md:max-w-xl mx-auto px-3 md:px-4 pt-4 pb-6">
                <div className="p-3.5 bg-surface-container-low rounded-2xl border border-outline-variant/80 flex items-center justify-between shadow-2xs">
                  <div className="flex items-center gap-2.5">
                    <div className="w-9 h-9 rounded-xl bg-primary/10 text-primary flex items-center justify-center font-bold">
                      <span className="material-symbols-outlined text-[20px]">admin_panel_settings</span>
                    </div>
                    <div>
                      <h4 className="font-bold text-xs text-primary font-headline-sm">સુપર એડમિન / સ્ટાફ લૉગિન</h4>
                      <p className="text-[11px] text-on-surface-variant font-label-sm">
                        લાઈસન્સ જનરેટર અને SBI કંટ્રોલ રૂમ
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => setIsAuthModalOpen(true)}
                    className="px-3.5 py-1.5 bg-primary text-white text-xs font-bold rounded-xl active:scale-95 shadow-xs cursor-pointer hover:bg-primary/90 flex items-center gap-1"
                  >
                    <span className="material-symbols-outlined text-[15px]">lock_open</span>
                    <span>લૉગિન</span>
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </main>

      {/* Floating Soundbox Banner */}
      <SoundboxBanner
        visible={banner.visible}
        title={banner.title}
        message={banner.message}
        onDismiss={() => setBanner((prev) => ({ ...prev, visible: false }))}
      />

      {/* Admin Authentication Modal */}
      <AdminAuthModal
        isOpen={isAuthModalOpen}
        onClose={() => setIsAuthModalOpen(false)}
        onSuccess={() => {
          showSoundboxBanner('સુરક્ષિત એડમિન લૉગિન', 'તમે એડમિન તરીકે સફળતાપૂર્વક પ્રમાણિત થયા છો.');
          setActiveTab('admin');
        }}
      />

      {/* 22 Indian Languages Switcher Modal */}
      <LanguageModal />

      {/* Bottom Nav with strictly role-governed tabs */}
      <BottomNav activeTab={activeTab} onTabChange={setActiveTab} />
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <LanguageProvider>
        <MainContent />
      </LanguageProvider>
    </AuthProvider>
  );
}
