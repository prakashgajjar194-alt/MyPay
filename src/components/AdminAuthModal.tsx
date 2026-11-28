import React, { useState } from 'react';
import {
  useAuth,
  SUPER_ADMIN_NAME,
  SUPER_ADMIN_EMAIL,
  SUPER_ADMIN_MOBILE,
  SUPER_ADMIN_DEFAULT_PASS,
} from '../context/AuthContext';
import { MyPayLogo } from './MyPayLogo';

interface AdminAuthModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

export const AdminAuthModal: React.FC<AdminAuthModalProps> = ({ isOpen, onClose, onSuccess }) => {
  const { loginUser, registerUser, sendPasswordReset, authError, clearAuthError } = useAuth();

  const [mode, setMode] = useState<'login' | 'register' | 'forgot_password'>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [mobile, setMobile] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);
  const [resetStatus, setResetStatus] = useState<string | null>(null);

  if (!isOpen) return null;

  const handleModeSwitch = (newMode: 'login' | 'register' | 'forgot_password') => {
    setMode(newMode);
    clearAuthError();
    setLocalError(null);
    setResetStatus(null);
  };

  // Pre-fill SuperAdmin credentials for Prakash Gajjar
  const handleFillSuperAdmin = () => {
    setEmail(SUPER_ADMIN_EMAIL);
    setPassword(SUPER_ADMIN_DEFAULT_PASS);
    setDisplayName(SUPER_ADMIN_NAME);
    setMobile(SUPER_ADMIN_MOBILE);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    clearAuthError();
    setResetStatus(null);

    if (mode === 'forgot_password') {
      if (!email.trim()) {
        setLocalError('કૃપા કરીને તમારો ઈમેઈલ લખો.');
        return;
      }
      setIsSubmitting(true);
      try {
        const msg = await sendPasswordReset(email.trim());
        setResetStatus(msg);
      } catch (err: unknown) {
        setLocalError(err instanceof Error ? err.message : 'પાસવર્ડ રીસેટ મોકલવામાં નિષ્ફળ.');
      } finally {
        setIsSubmitting(false);
      }
      return;
    }

    if (!email.trim() || !password.trim()) {
      setLocalError('કૃપા કરીને ઈમેઈલ અને પાસવર્ડ બંને દાખલ કરો.');
      return;
    }

    setIsSubmitting(true);
    try {
      if (mode === 'login') {
        await loginUser(email, password);
      } else {
        await registerUser(email, password, displayName, mobile, 'user');
      }
      onSuccess();
      onClose();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'કંઈક ખોટું થયું.';
      setLocalError(msg);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-primary/80 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-surface-container-lowest rounded-2xl shadow-2xl border-2 border-primary-container overflow-hidden animate-in zoom-in-95">
        {/* Modal Top Banner */}
        <div className="bg-primary-container text-on-primary px-5 py-4 flex items-center justify-between border-b border-outline/20">
          <div className="flex items-center gap-2.5">
            <MyPayLogo size={36} />
            <div>
              <div className="flex items-center gap-1.5">
                <span className="text-[10px] bg-secondary px-1.5 py-0.2 rounded font-bold text-white uppercase">
                  MyPay POS
                </span>
                <h2 className="font-headline-sm text-headline-sm text-surface-container-lowest font-bold text-sm">
                  {mode === 'login'
                    ? 'સુરક્ષિત એડમિન લૉગિન'
                    : mode === 'register'
                    ? 'નવું યુઝર રજીસ્ટ્રેશન'
                    : 'સુપર એડમિન પાસવર્ડ રીસેટ'}
                </h2>
              </div>
              <p className="font-label-sm text-label-sm text-on-primary-container text-[11px]">
                સુપર એડમિન: {SUPER_ADMIN_NAME} ({SUPER_ADMIN_MOBILE})
              </p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-surface-container-lowest/10 flex items-center justify-center text-surface-bright hover:bg-surface-container-lowest/20 active:scale-95"
            aria-label="Close"
          >
            <span className="material-symbols-outlined text-[20px]">close</span>
          </button>
        </div>

        {/* Security Alert Strip */}
        <div className="bg-[#FEF3C7] border-b border-[#FDE68A] px-4 py-2 flex items-center gap-2 text-xs text-[#92400E]">
          <span className="material-symbols-outlined text-base text-[#D97706] material-symbols-fill shrink-0">
            verified_user
          </span>
          <span className="leading-tight text-[11px]">
            <strong>સુરક્ષા નિયમ:</strong> ફક્ત સુપર એડમિન ({SUPER_ADMIN_NAME}) જ નવા એડમિન બનાવી શકે છે અને પ્લાન મંજૂર કરી શકે છે.
          </span>
        </div>

        {/* Mode Switch Tabs */}
        <div className="p-4 pt-3">
          <div className="flex bg-surface-container rounded-xl p-1 mb-3 border border-outline-variant/60">
            <button
              type="button"
              onClick={() => handleModeSwitch('login')}
              className={`flex-1 py-1.5 text-xs font-bold rounded-lg transition-all flex items-center justify-center gap-1 ${
                mode === 'login'
                  ? 'bg-surface-container-lowest text-primary shadow-xs'
                  : 'text-on-surface-variant hover:text-on-surface'
              }`}
            >
              <span className="material-symbols-outlined text-sm">login</span>
              <span>લૉગિન</span>
            </button>
            <button
              type="button"
              onClick={() => handleModeSwitch('register')}
              className={`flex-1 py-1.5 text-xs font-bold rounded-lg transition-all flex items-center justify-center gap-1 ${
                mode === 'register'
                  ? 'bg-surface-container-lowest text-primary shadow-xs'
                  : 'text-on-surface-variant hover:text-on-surface'
              }`}
            >
              <span className="material-symbols-outlined text-sm">person_add</span>
              <span>રજીસ્ટ્રેશન</span>
            </button>
            <button
              type="button"
              onClick={() => handleModeSwitch('forgot_password')}
              className={`flex-1 py-1.5 text-xs font-bold rounded-lg transition-all flex items-center justify-center gap-1 ${
                mode === 'forgot_password'
                  ? 'bg-surface-container-lowest text-primary shadow-xs'
                  : 'text-on-surface-variant hover:text-on-surface'
              }`}
            >
              <span className="material-symbols-outlined text-sm">lock_reset</span>
              <span>પાસવર્ડ રીસેટ</span>
            </button>
          </div>

          {/* Error Message Display */}
          {(localError || authError) && (
            <div className="mb-3 p-2.5 bg-error-container text-on-error-container rounded-xl border border-error/30 text-xs flex items-start gap-2">
              <span className="material-symbols-outlined text-base text-error shrink-0 mt-0.5">
                error
              </span>
              <span className="font-medium leading-relaxed">{localError || authError}</span>
            </div>
          )}

          {/* Reset Success Message */}
          {resetStatus && (
            <div className="mb-3 p-2.5 bg-secondary-container text-on-secondary-container rounded-xl border border-secondary/30 text-xs flex items-start gap-2">
              <span className="material-symbols-outlined text-base text-secondary shrink-0 mt-0.5 material-symbols-fill">
                check_circle
              </span>
              <span className="font-medium leading-relaxed">{resetStatus}</span>
            </div>
          )}

          {/* Quick Pre-fill SuperAdmin Credentials banner */}
          <div className="mb-3 p-2.5 bg-secondary/10 border border-secondary/30 rounded-xl flex items-center justify-between">
            <div className="text-[11px] leading-tight text-primary">
              <span className="font-bold block">સુપર એડમિન (Prakash Gajjar):</span>
              <span className="text-on-surface-variant font-mono">prakashgajjar194@gmail.com</span>
            </div>
            <button
              type="button"
              onClick={handleFillSuperAdmin}
              className="px-2.5 py-1 bg-secondary text-white text-[11px] font-bold rounded-lg shadow-xs hover:bg-secondary/90 active:scale-95 transition-all"
            >
              1-ક્લિક લોડ (Pl@12345)
            </button>
          </div>

          {/* Auth Form */}
          <form onSubmit={handleSubmit} className="space-y-2.5">
            {mode === 'register' && (
              <>
                <div className="space-y-1">
                  <label className="text-xs font-bold text-primary flex items-center justify-between">
                    <span>પૂરું નામ (Full Name)</span>
                    <span className="text-error text-xs">*</span>
                  </label>
                  <div className="relative">
                    <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
                      badge
                    </span>
                    <input
                      type="text"
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      placeholder="દા.ત. પ્રકાશ ગજ્જર"
                      required
                      className="w-full bg-surface-container-low border border-outline-variant rounded-xl pl-9 pr-3 py-2 text-xs text-primary focus:bg-surface-container-lowest focus:border-secondary focus:outline-none"
                    />
                  </div>
                </div>

                <div className="space-y-1">
                  <label className="text-xs font-bold text-primary flex items-center justify-between">
                    <span>મોબાઈલ નંબર (Mobile)</span>
                    <span className="text-error text-xs">*</span>
                  </label>
                  <div className="relative">
                    <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
                      call
                    </span>
                    <input
                      type="tel"
                      value={mobile}
                      onChange={(e) => setMobile(e.target.value)}
                      placeholder="9824775135"
                      maxLength={10}
                      required
                      className="w-full bg-surface-container-low border border-outline-variant rounded-xl pl-9 pr-3 py-2 text-xs text-primary focus:bg-surface-container-lowest focus:border-secondary focus:outline-none"
                    />
                  </div>
                </div>
              </>
            )}

            {/* Email Field */}
            <div className="space-y-1">
              <label className="text-xs font-bold text-primary flex items-center justify-between">
                <span>ઈમેઈલ એડ્રેસ (Email ID)</span>
                <span className="text-error text-xs">*</span>
              </label>
              <div className="relative">
                <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
                  mail
                </span>
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="prakashgajjar194@gmail.com"
                  required
                  className="w-full bg-surface-container-low border border-outline-variant rounded-xl pl-9 pr-3 py-2 text-xs text-primary focus:bg-surface-container-lowest focus:border-secondary focus:outline-none"
                />
              </div>
            </div>

            {/* Password Field */}
            {mode !== 'forgot_password' && (
              <div className="space-y-1">
                <div className="flex justify-between items-center">
                  <label className="text-xs font-bold text-primary flex items-center justify-between">
                    <span>પાસવર્ડ (Password)</span>
                  </label>
                  {mode === 'login' && (
                    <button
                      type="button"
                      onClick={() => handleModeSwitch('forgot_password')}
                      className="text-[11px] text-secondary font-semibold hover:underline"
                    >
                      પાસવર્ડ ભૂલી ગયા?
                    </button>
                  )}
                </div>
                <div className="relative">
                  <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
                    lock
                  </span>
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="••••••••"
                    required
                    className="w-full bg-surface-container-low border border-outline-variant rounded-xl pl-9 pr-10 py-2 text-xs text-primary focus:bg-surface-container-lowest focus:border-secondary focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword(!showPassword)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-outline hover:text-primary p-0.5"
                    aria-label="Toggle password visibility"
                  >
                    <span className="material-symbols-outlined text-[18px]">
                      {showPassword ? 'visibility_off' : 'visibility'}
                    </span>
                  </button>
                </div>
              </div>
            )}

            {/* Submit Button */}
            <button
              type="submit"
              disabled={isSubmitting}
              className="w-full mt-2 py-3 bg-secondary text-on-secondary rounded-xl font-headline-sm text-xs font-bold flex items-center justify-center gap-2 shadow-md hover:bg-secondary/90 active:scale-[0.98] transition-all disabled:opacity-50 cursor-pointer"
            >
              {isSubmitting ? (
                <>
                  <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin"></span>
                  <span>પ્રક્રિયા ચાલુ છે...</span>
                </>
              ) : mode === 'login' ? (
                <>
                  <span className="material-symbols-outlined text-[18px]">verified_user</span>
                  <span>લૉગિન કરો (Login)</span>
                </>
              ) : mode === 'register' ? (
                <>
                  <span className="material-symbols-outlined text-[18px]">how_to_reg</span>
                  <span>નવી નોંધણી કરો (Register)</span>
                </>
              ) : (
                <>
                  <span className="material-symbols-outlined text-[18px]">send</span>
                  <span>પાસવર્ડ રીસેટ લિંક મોકલો</span>
                </>
              )}
            </button>
          </form>

          {/* Close/Cancel Return to Counter */}
          <div className="mt-3 text-center">
            <button
              type="button"
              onClick={onClose}
              className="text-xs text-on-surface-variant hover:text-primary font-medium hover:underline"
            >
              ગ્રાહક પેમેન્ટ કાઉન્ટર પર પાછા જાઓ
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
