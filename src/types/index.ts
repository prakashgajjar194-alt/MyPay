export type AuthRole = 'superadmin' | 'admin' | 'user';

export interface AdminUserProfile {
  uid: string;
  email: string;
  displayName: string;
  mobile?: string;
  role: AuthRole;
  createdAt: string;
  adminBadgeId: string;
}

export interface BankDetails {
  bankName: string;
  accountNumber: string;
  ifscCode: string;
  accountHolder: string;
  branchName?: string;
  upiId?: string;
  lastUpdated?: string;
  updatedBy?: string;
}

export interface SubscriptionPlan {
  id: string;
  name: string;
  price: number;
  duration: string;
  description: string;
  status: 'approved' | 'pending_approval' | 'rejected';
  createdBy: string;
  createdByName: string;
  approvedBy?: string;
  createdAt: string;
}

export interface Transaction {
  id: string;
  customerName: string;
  upiRef: string;
  time: string;
  date: string; // YYYY-MM-DD
  amount: number;
  status: 'success' | 'pending' | 'failed';
  announced: boolean;
  app?: 'GPay' | 'PhonePe' | 'Paytm' | 'BHIM' | 'Other';
  items?: Array<{ name: string; qty: number; price: number }>;
  type?: 'sell' | 'buy';
  supplierName?: string;
}

export interface MerchantConfig {
  shopName: string;
  ownerName: string;
  category: string;
  storeType?: string;
  language?: string;
  upiId: string;
  soundboxEnabled: boolean;
  licenseKey: string;
  isLicensed: boolean;
  licenseTier: 'trial' | '1Month' | '1Year' | 'Lifetime';
  licenseExpiry: string;
  trialDaysLeft: number;
  referralCode?: string;
  referredBy?: string;
  referralCount?: number;
  earnedFreeMonths?: number;
}

export interface GeneratedLicense {
  id?: string;
  key: string;
  shopName: string;
  mobile: string;
  plan: string;
  amount: number;
  status: 'active' | 'unused' | 'revoked';
  expiryDate: string;
  createdDate: string;
  createdBy?: string;
}

export interface InventoryItem {
  id: string;
  name: string;
  category: string;
  sellingPrice: number;
  costPrice: number;
  stockQuantity: number;
  unit: string;
  lowStockThreshold: number;
  barcode?: string;
  updatedAt?: string;
}

export interface CartItem {
  item: InventoryItem;
  quantity: number;
}
