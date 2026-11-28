import React, { createContext, useContext, useEffect, useState } from 'react';
import {
  User,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  signOut,
  sendPasswordResetEmail,
  updatePassword,
} from 'firebase/auth';
import {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  collection,
  onSnapshot,
  query,
} from 'firebase/firestore';
import { auth, db } from '../services/firebase';
import { AdminUserProfile, AuthRole, BankDetails, SubscriptionPlan } from '../types';

export const SUPER_ADMIN_NAME = 'Prakash Gajjar';
export const SUPER_ADMIN_MOBILE = '9824775135';
export const SUPER_ADMIN_EMAIL = 'prakashgajjar194@gmail.com';
export const SUPER_ADMIN_DEFAULT_PASS = 'Pl@12345';

// Default SBI Bank Details (Protected: editable ONLY by SuperAdmin)
export const DEFAULT_SBI_BANK: BankDetails = {
  bankName: 'State Bank of India (SBI)',
  accountNumber: '3211187661',
  ifscCode: 'SBIN0009399',
  accountHolder: 'Prakash Gajjar (SuperAdmin)',
  branchName: 'Ahmedabad Main Branch',
  upiId: '9824775135@sbi',
  lastUpdated: '2026-09-28',
  updatedBy: SUPER_ADMIN_EMAIL,
};

interface AuthContextType {
  currentUser: User | null;
  adminProfile: AdminUserProfile | null;
  isSuperAdmin: boolean;
  isAdmin: boolean;
  loading: boolean;
  loginUser: (email: string, pass: string) => Promise<void>;
  registerUser: (
    email: string,
    pass: string,
    displayName: string,
    mobile: string,
    requestedRole?: AuthRole
  ) => Promise<void>;
  logout: () => Promise<void>;
  sendPasswordReset: (email: string) => Promise<string>;
  changeSuperAdminPassword: (newPass: string) => Promise<void>;
  assignRole: (targetUid: string, newRole: AuthRole) => Promise<void>;
  authError: string | null;
  clearAuthError: () => void;
  // Global SBI bank details
  bankDetails: BankDetails;
  updateBankDetails: (newDetails: Partial<BankDetails>) => Promise<void>;
  // Global Subscription Plans
  plans: SubscriptionPlan[];
  createSubscriptionPlan: (name: string, price: number, duration: string, description: string) => Promise<void>;
  approveSubscriptionPlan: (planId: string) => Promise<void>;
  rejectSubscriptionPlan: (planId: string) => Promise<void>;
  allUsers: AdminUserProfile[];
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [currentUser, setCurrentUser] = useState<User | null>(null);
  const [adminProfile, setAdminProfile] = useState<AdminUserProfile | null>(null);
  const [loading, setLoading] = useState<boolean>(true);
  const [authError, setAuthError] = useState<string | null>(null);
  const [bankDetails, setBankDetails] = useState<BankDetails>(DEFAULT_SBI_BANK);
  const [plans, setPlans] = useState<SubscriptionPlan[]>([
    {
      id: 'plan-1',
      name: '૧ મહિનો (Starter Plan)',
      price: 99,
      duration: '1Month',
      description: 'નાના વેપારીઓ માટે ૧ મહિનાનો સ્ટાર્ટર પ્લાન',
      status: 'approved',
      createdBy: SUPER_ADMIN_EMAIL,
      createdByName: 'Prakash Gajjar',
      approvedBy: SUPER_ADMIN_EMAIL,
      createdAt: '2026-03-01',
    },
    {
      id: 'plan-2',
      name: '૧ વર્ષ ગોલ્ડ (Gold Tier)',
      price: 999,
      duration: '1Year',
      description: 'સૌથી વધુ પસંદ કરાતો ૧૨ મહિનાનો ગોલ્ડ પ્લાન',
      status: 'approved',
      createdBy: SUPER_ADMIN_EMAIL,
      createdByName: 'Prakash Gajjar',
      approvedBy: SUPER_ADMIN_EMAIL,
      createdAt: '2026-03-01',
    },
    {
      id: 'plan-3',
      name: 'લાઈફટાઇમ અનલિમિટેડ (Lifetime Pro)',
      price: 2499,
      duration: 'Lifetime',
      description: 'કાયમી મફત અપડેટ્સ અને અમર્યાદિત કલેક્શન',
      status: 'approved',
      createdBy: SUPER_ADMIN_EMAIL,
      createdByName: 'Prakash Gajjar',
      approvedBy: SUPER_ADMIN_EMAIL,
      createdAt: '2026-03-01',
    },
  ]);
  const [allUsers, setAllUsers] = useState<AdminUserProfile[]>([]);

  const clearAuthError = () => setAuthError(null);

  // Sync SBI bank details from Firestore
  useEffect(() => {
    try {
      const docRef = doc(db, 'system', 'settlement_bank');
      const unsubscribe = onSnapshot(
        docRef,
        (snap) => {
          if (snap.exists()) {
            setBankDetails(snap.data() as BankDetails);
          } else {
            // Seed initial SBI bank details into Firestore
            setDoc(docRef, DEFAULT_SBI_BANK).catch(() => {});
          }
        },
        () => {
          // Fallback to local default
          setBankDetails(DEFAULT_SBI_BANK);
        }
      );
      return () => unsubscribe();
    } catch {
      setBankDetails(DEFAULT_SBI_BANK);
    }
  }, []);

  // Sync Subscription Plans from Firestore
  useEffect(() => {
    try {
      const colRef = collection(db, 'plans');
      const unsubscribe = onSnapshot(
        colRef,
        (snap) => {
          if (!snap.empty) {
            const list: SubscriptionPlan[] = [];
            snap.forEach((d) => {
              list.push({ id: d.id, ...(d.data() as Omit<SubscriptionPlan, 'id'>) });
            });
            setPlans(list);
          }
        },
        (err) => {
          console.warn('Plans stream error:', err);
        }
      );
      return () => unsubscribe();
    } catch (e) {
      console.warn('Could not listen to plans:', e);
    }
  }, []);

  // Sync all users for SuperAdmin view
  useEffect(() => {
    try {
      const colRef = collection(db, 'users');
      const unsubscribe = onSnapshot(
        colRef,
        (snap) => {
          if (!snap.empty) {
            const ulist: AdminUserProfile[] = [];
            snap.forEach((d) => {
              ulist.push(d.data() as AdminUserProfile);
            });
            setAllUsers(ulist);
          }
        },
        () => {}
      );
      return () => unsubscribe();
    } catch {}
  }, []);

  // Auth state monitor
  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, async (user) => {
      setCurrentUser(user);
      if (user) {
        try {
          const isSuperAdminEmail =
            user.email?.toLowerCase().trim() === SUPER_ADMIN_EMAIL.toLowerCase().trim();

          const userDocRef = doc(db, 'users', user.uid);
          const snap = await getDoc(userDocRef);

          if (snap.exists()) {
            const data = snap.data() as Partial<AdminUserProfile>;
            const role: AuthRole = isSuperAdminEmail ? 'superadmin' : (data.role || 'user');
            setAdminProfile({
              uid: user.uid,
              email: user.email || '',
              displayName: isSuperAdminEmail ? SUPER_ADMIN_NAME : (data.displayName || 'MyPay User'),
              mobile: isSuperAdminEmail ? SUPER_ADMIN_MOBILE : (data.mobile || ''),
              role,
              createdAt: data.createdAt || new Date().toISOString(),
              adminBadgeId: isSuperAdminEmail ? 'SUPER-ADM-01' : (data.adminBadgeId || `ADM-${user.uid.slice(0, 4).toUpperCase()}`),
            });
          } else {
            // Auto-provision profile
            const newRole: AuthRole = isSuperAdminEmail ? 'superadmin' : 'user';
            const newProfile: AdminUserProfile = {
              uid: user.uid,
              email: user.email || '',
              displayName: isSuperAdminEmail ? SUPER_ADMIN_NAME : 'MyPay User',
              mobile: isSuperAdminEmail ? SUPER_ADMIN_MOBILE : '',
              role: newRole,
              createdAt: new Date().toISOString(),
              adminBadgeId: isSuperAdminEmail ? 'SUPER-ADM-01' : `USER-${user.uid.slice(0, 4).toUpperCase()}`,
            };
            await setDoc(userDocRef, newProfile).catch(() => {});
            setAdminProfile(newProfile);
          }
        } catch (err) {
          console.warn('Profile read fallback:', err);
          if (user.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase()) {
            setAdminProfile({
              uid: user.uid,
              email: user.email,
              displayName: SUPER_ADMIN_NAME,
              mobile: SUPER_ADMIN_MOBILE,
              role: 'superadmin',
              createdAt: new Date().toISOString(),
              adminBadgeId: 'SUPER-ADM-01',
            });
          }
        }
      } else {
        setAdminProfile(null);
      }
      setLoading(false);
    });

    return () => unsubscribe();
  }, []);

  const loginUser = async (email: string, pass: string) => {
    setLoading(true);
    setAuthError(null);
    try {
      const cleanEmail = email.trim();
      const isSuperAdminEmail = cleanEmail.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase();

      // Check if trying to sign in as SuperAdmin with default credentials
      try {
        await signInWithEmailAndPassword(auth, cleanEmail, pass);
      } catch (authErr: unknown) {
        const authMessage = authErr instanceof Error ? authErr.message : '';
        // If SuperAdmin hasn't been created in Firebase Auth yet, auto-create them!
        if (isSuperAdminEmail && pass === SUPER_ADMIN_DEFAULT_PASS) {
          try {
            const userCred = await createUserWithEmailAndPassword(auth, cleanEmail, pass);
            const user = userCred.user;
            const superProfile: AdminUserProfile = {
              uid: user.uid,
              email: cleanEmail,
              displayName: SUPER_ADMIN_NAME,
              mobile: SUPER_ADMIN_MOBILE,
              role: 'superadmin',
              createdAt: new Date().toISOString(),
              adminBadgeId: 'SUPER-ADM-01',
            };
            await setDoc(doc(db, 'users', user.uid), superProfile).catch(() => {});
            setAdminProfile(superProfile);
            return;
          } catch {
            // Already exists or another error, re-throw
            throw authErr;
          }
        }
        throw authErr;
      }
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'લૉગિન નિષ્ફળ ગયું.';
      let friendly = message;
      if (message.includes('auth/invalid-credential') || message.includes('auth/wrong-password')) {
        friendly = 'ખોટો ઈમેઈલ અથવા પાસવર્ડ છે. સુપર એડમિન માટે ડિફોલ્ટ પાસવર્ડ Pl@12345 વાપરો.';
      } else if (message.includes('auth/user-not-found')) {
        friendly = 'આ ઈમેઈલ સાથે ખાતું મળ્યું નથી. કૃપા કરીને પ્રથમ વખત રજીસ્ટર કરો.';
      }
      setAuthError(friendly);
      throw new Error(friendly);
    } finally {
      setLoading(false);
    }
  };

  const registerUser = async (
    email: string,
    pass: string,
    displayName: string,
    mobile: string,
    requestedRole: AuthRole = 'user'
  ) => {
    setLoading(true);
    setAuthError(null);
    try {
      const cleanEmail = email.trim();
      const isSuper = cleanEmail.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase();

      // High security constraint: ONLY SuperAdmin can create an Admin!
      // If an unauthenticated or non-superadmin user tries to request 'admin', reject!
      const currentIsSuper =
        currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
        adminProfile?.role === 'superadmin';

      let assignedRole: AuthRole = 'user';
      if (isSuper) {
        assignedRole = 'superadmin';
      } else if (requestedRole === 'admin') {
        if (!currentIsSuper) {
          throw new Error(
            'અનધિકૃત પ્રયાસ! ફક્ત સુપર એડમિન (Prakash Gajjar) જ નવા એડમિન બનાવી શકે છે.'
          );
        }
        assignedRole = 'admin';
      }

      if (pass.length < 6) {
        throw new Error('પાસવર્ડ ઓછામાં ઓછો ૬ અક્ષરોનો હોવો જોઈએ.');
      }

      const userCred = await createUserWithEmailAndPassword(auth, cleanEmail, pass);
      const user = userCred.user;

      const profile: AdminUserProfile = {
        uid: user.uid,
        email: cleanEmail,
        displayName: displayName.trim() || (isSuper ? SUPER_ADMIN_NAME : 'MyPay User'),
        mobile: mobile.trim() || (isSuper ? SUPER_ADMIN_MOBILE : ''),
        role: assignedRole,
        createdAt: new Date().toISOString(),
        adminBadgeId: isSuper
          ? 'SUPER-ADM-01'
          : assignedRole === 'admin'
          ? `ADM-${Math.floor(1000 + Math.random() * 9000)}`
          : `USR-${Math.floor(1000 + Math.random() * 9000)}`,
      };

      await setDoc(doc(db, 'users', user.uid), profile).catch(() => {});
      setAdminProfile(profile);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'નોંધણી નિષ્ફળ ગઈ.';
      let friendly = message;
      if (message.includes('auth/email-already-in-use')) {
        friendly = 'આ ઈમેઈલ પહેલેથી રજીસ્ટર્ડ છે. કૃપા કરીને લૉગિન કરો.';
      }
      setAuthError(friendly);
      throw new Error(friendly);
    } finally {
      setLoading(false);
    }
  };

  const logout = async () => {
    setLoading(true);
    try {
      await signOut(auth);
      setCurrentUser(null);
      setAdminProfile(null);
    } finally {
      setLoading(false);
    }
  };

  // Password Reset Feature (Requested: SuperAdmin password reset)
  const sendPasswordReset = async (email: string): Promise<string> => {
    const targetEmail = email.trim() || SUPER_ADMIN_EMAIL;
    try {
      await sendPasswordResetEmail(auth, targetEmail);
      return `પાસવર્ડ રીસેટ લિંક ${targetEmail} પર સફળતાપૂર્વક મોકલવામાં આવી છે. ઈનબોક્સ ચેક કરો.`;
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : '';
      if (msg.includes('auth/user-not-found')) {
        throw new Error('આ ઈમેઈલ વાળો યુઝર મળ્યો નથી.');
      }
      throw new Error('પાસવર્ડ રીસેટ મોકલવામાં સમસ્યા આવી. કૃપા કરીને ઈમેઈલ ચકાસો.');
    }
  };

  // In-app SuperAdmin password change
  const changeSuperAdminPassword = async (newPass: string) => {
    if (!currentUser) throw new Error('કોઈ લૉગિન યુઝર મળ્યો નથી.');
    if (newPass.length < 6) throw new Error('નવો પાસવર્ડ ઓછામાં ઓછો ૬ અક્ષરનો હોવો જોઈએ.');
    await updatePassword(currentUser, newPass);
  };

  // Role Assignment: ONLY SuperAdmin can assign roles!
  const assignRole = async (targetUid: string, newRole: AuthRole) => {
    const currentIsSuper =
      currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
      adminProfile?.role === 'superadmin';

    if (!currentIsSuper) {
      throw new Error('ફક્ત સુપર એડમિન (Prakash Gajjar) જ રોલ બદલી શકે છે!');
    }

    await updateDoc(doc(db, 'users', targetUid), { role: newRole });
    setAllUsers((prev) =>
      prev.map((u) => (u.uid === targetUid ? { ...u, role: newRole } : u))
    );
  };

  // Update SBI Bank Details: ONLY SuperAdmin can change!
  const updateBankDetails = async (newDetails: Partial<BankDetails>) => {
    const currentIsSuper =
      currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
      adminProfile?.role === 'superadmin';

    if (!currentIsSuper) {
      throw new Error('સુરક્ષા નિયમ: SBI બેંક વિગતો ફક્ત સુપર એડમિન જ બદલી શકે છે!');
    }

    const updated: BankDetails = {
      ...bankDetails,
      ...newDetails,
      lastUpdated: new Date().toISOString().slice(0, 10),
      updatedBy: SUPER_ADMIN_EMAIL,
    };

    setBankDetails(updated);
    await setDoc(doc(db, 'system', 'settlement_bank'), updated).catch(() => {});
  };

  // Create Subscription Plan (Admins can propose, marked as pending_approval)
  const createSubscriptionPlan = async (
    name: string,
    price: number,
    duration: string,
    description: string
  ) => {
    const isSuper =
      currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
      adminProfile?.role === 'superadmin';

    const newPlanId = `plan-${Date.now()}`;
    const newPlan: SubscriptionPlan = {
      id: newPlanId,
      name,
      price,
      duration,
      description,
      // If created by SuperAdmin, auto-approved; if created by User Admin, requires SuperAdmin Approval!
      status: isSuper ? 'approved' : 'pending_approval',
      createdBy: currentUser?.email || 'admin@mypay.in',
      createdByName: adminProfile?.displayName || 'Admin',
      approvedBy: isSuper ? SUPER_ADMIN_EMAIL : undefined,
      createdAt: new Date().toISOString().slice(0, 10),
    };

    setPlans((prev) => [newPlan, ...prev]);
    await setDoc(doc(db, 'plans', newPlanId), newPlan).catch(() => {});
  };

  // SuperAdmin Plan Approval
  const approveSubscriptionPlan = async (planId: string) => {
    const isSuper =
      currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
      adminProfile?.role === 'superadmin';

    if (!isSuper) {
      throw new Error('ફક્ત સુપર એડમિન જ સબ્સ્ક્રિપ્શન પ્લાન મંજૂર કરી શકે છે.');
    }

    setPlans((prev) =>
      prev.map((p) =>
        p.id === planId ? { ...p, status: 'approved', approvedBy: SUPER_ADMIN_EMAIL } : p
      )
    );
    await updateDoc(doc(db, 'plans', planId), {
      status: 'approved',
      approvedBy: SUPER_ADMIN_EMAIL,
    }).catch(() => {});
  };

  const rejectSubscriptionPlan = async (planId: string) => {
    const isSuper =
      currentUser?.email?.toLowerCase() === SUPER_ADMIN_EMAIL.toLowerCase() ||
      adminProfile?.role === 'superadmin';

    if (!isSuper) {
      throw new Error('ફક્ત સુપર એડમિન જ સબ્સ્ક્રિપ્શન પ્લાન નામંજૂર કરી શકે છે.');
    }

    setPlans((prev) =>
      prev.map((p) => (p.id === planId ? { ...p, status: 'rejected' } : p))
    );
    await updateDoc(doc(db, 'plans', planId), {
      status: 'rejected',
    }).catch(() => {});
  };

  const isSuperAdmin =
    currentUser != null &&
    (currentUser.email?.toLowerCase().trim() === SUPER_ADMIN_EMAIL.toLowerCase().trim() ||
      adminProfile?.role === 'superadmin');

  const isAdmin = isSuperAdmin || adminProfile?.role === 'admin';

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        adminProfile,
        isSuperAdmin,
        isAdmin,
        loading,
        loginUser,
        registerUser,
        logout,
        sendPasswordReset,
        changeSuperAdminPassword,
        assignRole,
        authError,
        clearAuthError,
        bankDetails,
        updateBankDetails,
        plans,
        createSubscriptionPlan,
        approveSubscriptionPlan,
        rejectSubscriptionPlan,
        allUsers,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
