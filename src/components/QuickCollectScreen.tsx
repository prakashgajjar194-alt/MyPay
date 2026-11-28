import React, { useState, useEffect } from 'react';
import { QRCodeDisplay } from './QRCodeDisplay';
import { MerchantConfig, InventoryItem, Transaction } from '../types';
import { useAuth } from '../context/AuthContext';
import { NavTab } from './BottomNav';
import { INITIAL_INVENTORY_ITEMS } from './InventoryScreen';
import {
  deductInventoryStock,
  addInventoryStock,
  createItemWithStock,
  STORAGE_KEY_INVENTORY,
} from '../services/inventoryService';
import { collection, onSnapshot } from 'firebase/firestore';
import { db } from '../services/firebase';

interface QuickCollectScreenProps {
  config: MerchantConfig;
  onOpenLicenseConsole: () => void;
  onOpenDedicatedQR: (amount: number) => void;
  onPaymentReceived: (
    amount: number,
    customerName?: string,
    items?: Array<{ id?: string; name: string; qty: number; price: number }>,
    txType?: 'sell' | 'buy',
    supplierName?: string
  ) => void;
  onNavigateTab?: (tab: NavTab) => void;
}

export const QuickCollectScreen: React.FC<QuickCollectScreenProps> = ({
  config,
  onOpenLicenseConsole,
  onOpenDedicatedQR,
  onPaymentReceived,
  onNavigateTab,
}) => {
  const { isSuperAdmin, isAdmin } = useAuth();

  // Mode switcher: 'sell' (Sell Bill POS) | 'buy' (Stock In Purchase) | 'keypad' (Quick Keypad Amount)
  const [activeMode, setActiveMode] = useState<'sell' | 'buy' | 'keypad'>('sell');

  // Keypad amount state
  const [keypadAmount, setKeypadAmount] = useState<string>('450');

  // Timer countdown for dynamic QR
  const [timeLeft, setTimeLeft] = useState<number>(299); // 4m 59s

  // Cart for Sell Bill itemized billing from inventory
  const [cart, setCart] = useState<Array<{ item: InventoryItem; qty: number }>>([]);

  // Product picker modal for Sell
  const [showItemPicker, setShowItemPicker] = useState<boolean>(false);
  const [pickerSearch, setPickerSearch] = useState<string>('');
  const [pickerCategory, setPickerCategory] = useState<string>('બધા');

  // Dedicated QR Presentation Modal
  const [showQRModal, setShowQRModal] = useState<boolean>(false);

  // Bill Receipt Modal
  const [showReceiptModal, setShowReceiptModal] = useState<boolean>(false);
  const [lastCompletedBill, setLastCompletedBill] = useState<{
    billNo: string;
    date: string;
    time: string;
    items: Array<{ name: string; qty: number; price: number }>;
    total: number;
    paymentMode: 'UPI' | 'Cash';
  } | null>(null);

  // Live Inventory State synced with Firestore and local cache
  const [inventoryList, setInventoryList] = useState<InventoryItem[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY_INVENTORY);
      return saved ? JSON.parse(saved) : INITIAL_INVENTORY_ITEMS;
    } catch {
      return INITIAL_INVENTORY_ITEMS;
    }
  });

  // Action Notification Banner
  const [toastMessage, setToastMessage] = useState<{
    type: 'success' | 'warning' | 'info';
    title: string;
    message: string;
    timestamp: number;
  } | null>(null);

  const showToast = (type: 'success' | 'warning' | 'info', title: string, message: string) => {
    const tObj = { type, title, message, timestamp: Date.now() };
    setToastMessage(tObj);
    setTimeout(() => {
      setToastMessage((cur) => (cur?.timestamp === tObj.timestamp ? null : cur));
    }, 5000);
  };

  // BUY (ખરીદી / Stock In) Form State
  const [buyMode, setBuyMode] = useState<'existing' | 'new'>('existing');
  const [buySelectedItemId, setBuySelectedItemId] = useState<string>('');
  const [buySearch, setBuySearch] = useState<string>('');
  const [buyQty, setBuyQty] = useState<number>(10);
  const [buyCostPrice, setBuyCostPrice] = useState<number>(0);
  const [buySellingPrice, setBuySellingPrice] = useState<number>(0);
  const [buySupplierName, setBuySupplierName] = useState<string>('');
  const [isBuyModalOpen, setIsBuyModalOpen] = useState<boolean>(false);

  // New Item details if adding brand new product during buy
  const [newBuyItemName, setNewBuyItemName] = useState<string>('');
  const [newBuyCategory, setNewBuyCategory] = useState<string>('સામાન્ય');
  const [newBuyUnit, setNewBuyUnit] = useState<string>('નંગ / પીસ (Pcs)');

  // Real-time Firestore Live Subscription for inventory
  useEffect(() => {
    try {
      const colRef = collection(db, 'inventory');
      const unsubscribe = onSnapshot(
        colRef,
        (snapshot) => {
          if (!snapshot.empty) {
            const list: InventoryItem[] = [];
            snapshot.forEach((d) => {
              const data = d.data();
              list.push({
                id: d.id,
                name: data.name || '',
                category: data.category || 'સામાન્ય',
                sellingPrice: Number(data.sellingPrice) || 0,
                costPrice: Number(data.costPrice) || 0,
                stockQuantity: Number(data.stockQuantity) || 0,
                unit: data.unit || 'નંગ',
                lowStockThreshold: Number(data.lowStockThreshold) || 5,
                barcode: data.barcode || '',
                updatedAt: data.updatedAt || new Date().toISOString().slice(0, 10),
              });
            });
            setInventoryList(list);
            try {
              localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify(list));
            } catch {}
          }
        },
        (error) => {
          console.warn('QuickCollect inventory sync note:', error);
        }
      );
      return () => unsubscribe();
    } catch (e) {
      console.warn('Firestore subscription error:', e);
    }
  }, []);

  // Set default buy item when inventory loads
  useEffect(() => {
    if (inventoryList.length > 0 && !buySelectedItemId) {
      const first = inventoryList[0];
      setBuySelectedItemId(first.id);
      setBuyCostPrice(first.costPrice || Math.round(first.sellingPrice * 0.8));
      setBuySellingPrice(first.sellingPrice);
    }
  }, [inventoryList, buySelectedItemId]);

  // Handle selected item change in buy mode
  const handleSelectBuyItem = (itemId: string) => {
    setBuySelectedItemId(itemId);
    const item = inventoryList.find((i) => i.id === itemId);
    if (item) {
      setBuyCostPrice(item.costPrice || Math.round(item.sellingPrice * 0.8));
      setBuySellingPrice(item.sellingPrice);
    }
  };

  // Timer countdown
  useEffect(() => {
    let timer: NodeJS.Timeout;
    if (showQRModal || (activeMode === 'sell' && cart.length > 0)) {
      timer = setInterval(() => {
        setTimeLeft((prev) => (prev > 0 ? prev - 1 : 299));
      }, 1000);
    }
    return () => clearInterval(timer);
  }, [showQRModal, activeMode, cart.length]);

  const formatTimer = (seconds: number) => {
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  };

  // CALCULATE SELL BILL TOTAL
  const sellBillTotal = cart.reduce(
    (sum, entry) => sum + entry.item.sellingPrice * entry.qty,
    0
  );
  const totalCartUnits = cart.reduce((sum, entry) => sum + entry.qty, 0);

  // Active Amount to pay:
  // In Sell mode: sellBillTotal (or keypad amount if cart empty)
  // In Keypad mode: parsed keypadAmount
  const currentPayableAmount =
    activeMode === 'sell' && cart.length > 0
      ? sellBillTotal
      : parseInt(keypadAmount || '0', 10);

  // Cart operations
  const handleAddItemToCart = (item: InventoryItem) => {
    setCart((prev) => {
      const existing = prev.find((entry) => entry.item.id === item.id);
      if (existing) {
        return prev.map((entry) =>
          entry.item.id === item.id ? { ...entry, qty: entry.qty + 1 } : entry
        );
      }
      return [...prev, { item, qty: 1 }];
    });
  };

  const handleDecreaseCartItem = (itemId: string) => {
    setCart((prev) =>
      prev
        .map((entry) => (entry.item.id === itemId ? { ...entry, qty: entry.qty - 1 } : entry))
        .filter((entry) => entry.qty > 0)
    );
  };

  const handleRemoveFromCart = (itemId: string) => {
    setCart((prev) => prev.filter((entry) => entry.item.id !== itemId));
  };

  // COMPLETE SALE (ચુકવણી પ્રાપ્ત થઈ - વેચાણ પૂર્ણ કરો)
  const handleCompleteSale = async (paymentMode: 'UPI' | 'Cash' = 'UPI') => {
    if (cart.length === 0 && currentPayableAmount <= 0) {
      showToast('warning', 'બિલ ખાલી છે', 'કૃપા કરીને વેચાણ બિલમાં આઇટમ્સ ઉમેરો.');
      return;
    }

    const billAmount = cart.length > 0 ? sellBillTotal : currentPayableAmount;
    const now = new Date();
    const billNo = `B-${now.getFullYear().toString().slice(-2)}${(now.getMonth() + 1)
      .toString()
      .padStart(2, '0')}-${Math.floor(1000 + Math.random() * 9000)}`;

    const itemsFormatted = cart.map((c) => ({
      id: c.item.id,
      name: c.item.name,
      qty: c.qty,
      price: c.item.sellingPrice,
    }));

    // 1. DEDUCT INVENTORY STOCK IMMEDIATELY in Firestore & local storage
    if (cart.length > 0) {
      const toDeduct = cart.map((c) => ({
        id: c.item.id,
        qty: c.qty,
        name: c.item.name,
      }));
      const deductRes = await deductInventoryStock(toDeduct);

      // Check if any item fell below threshold
      const lowStockAlerts = deductRes.updatedItems.filter((i) => i.newStock < 5);
      if (lowStockAlerts.length > 0) {
        const itemNames = lowStockAlerts.map((i) => `${i.name} (બાકી: ${i.newStock})`).join(', ');
        showToast(
          'warning',
          '🚨 ઓછો સ્ટોક એલર્ટ (< 5)',
          `નીચેની આઇટમ્સનો સ્ટોક ઓછો છે: ${itemNames}`
        );
      }
    }

    // 2. RECORD TRANSACTION IN LEDGER
    onPaymentReceived(
      billAmount,
      cart.length > 0
        ? `ગ્રાહક (બિલ #${billNo} - ${cart.length} આઇટમ્સ)`
        : 'ગ્રાહક (કાઉન્ટર વેચાણ)',
      itemsFormatted.length > 0 ? itemsFormatted : undefined,
      'sell'
    );

    // 3. STORE LAST BILL FOR RECEIPT
    setLastCompletedBill({
      billNo,
      date: now.toLocaleDateString('gu-IN'),
      time: now.toLocaleTimeString('gu-IN', { hour: '2-digit', minute: '2-digit', hour12: true }),
      items: itemsFormatted,
      total: billAmount,
      paymentMode,
    });

    // 4. RESET CART & SHOW CONFIRMATION
    setShowQRModal(false);
    setShowReceiptModal(true);
    showToast(
      'success',
      '✅ વેચાણ સફળ અને સ્ટોક અપડેટ થયો',
      `₹${billAmount.toLocaleString('en-IN')} નું વેચાણ પૂર્ણ થયું. સ્ટોક સફળતાપૂર્વક બાદ કરવામાં આવ્યો.`
    );
    setCart([]);
  };

  // CONFIRM PURCHASE (ખરીદી કન્ફર્મ કરો અને સ્ટોક ઉમેરો)
  const handleConfirmPurchase = async () => {
    if (buyQty <= 0) {
      showToast('warning', 'ખોટો જથ્થો', 'કૃપા કરીને ખરીદી જથ્થો ૧ કે તેથી વધુ રાખો.');
      return;
    }

    let targetItemId = buySelectedItemId;
    let targetItemName = '';
    let targetUnit = 'નંગ';

    if (buyMode === 'new') {
      if (!newBuyItemName.trim()) {
        showToast('warning', 'નામ જરૂરી છે', 'નવી પ્રોડક્ટનું નામ દાખલ કરો.');
        return;
      }
      const newItem = await createItemWithStock({
        name: newBuyItemName.trim(),
        category: newBuyCategory,
        unit: newBuyUnit,
        costPrice: buyCostPrice,
        sellingPrice: buySellingPrice || Math.round(buyCostPrice * 1.25),
        stockQuantity: buyQty,
        lowStockThreshold: 5,
      });
      targetItemId = newItem.id;
      targetItemName = newItem.name;
      targetUnit = newItem.unit;
    } else {
      const existing = inventoryList.find((i) => i.id === buySelectedItemId);
      if (!existing) {
        showToast('warning', 'પ્રોડક્ટ પસંદ કરો', 'ઇન્વેન્ટરીમાંથી પ્રોડક્ટ પસંદ કરો.');
        return;
      }
      targetItemName = existing.name;
      targetUnit = existing.unit;

      // Add Stock in Firestore & cache
      await addInventoryStock(buySelectedItemId, buyQty, buyCostPrice, buySellingPrice);
    }

    const totalCost = buyQty * buyCostPrice;
    const supplier = buySupplierName.trim() || 'સપ્લાયર (માલ ખરીદી)';

    // Log purchase transaction in history
    onPaymentReceived(
      totalCost,
      supplier,
      [
        {
          id: targetItemId,
          name: targetItemName,
          qty: buyQty,
          price: buyCostPrice,
        },
      ],
      'buy',
      supplier
    );

    setIsBuyModalOpen(false);
    showToast(
      'success',
      '🎉 ખરીદી સફળ: સ્ટોક વધ્યો!',
      `"${targetItemName}" નો સ્ટોક +${buyQty} ${targetUnit} ઉમેરાયો. કુલ ખરીદી: ₹${totalCost.toLocaleString(
        'en-IN'
      )}`
    );

    // Reset new item fields
    setNewBuyItemName('');
  };

  // Keypad handling
  const handleAppendNum = (num: string) => {
    if (keypadAmount.length >= 7) return;
    if (keypadAmount === '0' || keypadAmount === '') {
      setKeypadAmount(num);
    } else {
      setKeypadAmount((prev) => prev + num);
    }
  };

  const handleClearKeypad = () => setKeypadAmount('0');
  const handleBackspace = () => {
    if (keypadAmount.length > 1) {
      setKeypadAmount((prev) => prev.slice(0, -1));
    } else {
      setKeypadAmount('0');
    }
  };

  // Categories list from inventory for picker
  const distinctCategories = [
    'બધા',
    ...Array.from(new Set(inventoryList.map((i) => i.category))),
  ];

  // Filtered inventory in picker
  const filteredPickerItems = inventoryList.filter((item) => {
    const matchesCat = pickerCategory === 'બધા' || item.category === pickerCategory;
    const matchesSearch =
      !pickerSearch ||
      item.name.toLowerCase().includes(pickerSearch.toLowerCase()) ||
      item.category.toLowerCase().includes(pickerSearch.toLowerCase());
    return matchesCat && matchesSearch;
  });

  const selectedBuyItem = inventoryList.find((i) => i.id === buySelectedItemId);

  return (
    <div className="flex-1 w-full max-w-md md:max-w-xl mx-auto pt-14 pb-24 px-3 md:px-4 flex flex-col justify-between select-none font-body-md">
      {/* TOAST / BANNER ALERT NOTIFICATION */}
      {toastMessage && (
        <div
          className={`fixed top-14 left-1/2 -translate-x-1/2 z-50 w-[92%] max-w-md rounded-2xl p-3 shadow-xl border flex items-start gap-2.5 animate-in slide-in-from-top-4 ${
            toastMessage.type === 'success'
              ? 'bg-emerald-50 border-emerald-300 text-emerald-900'
              : toastMessage.type === 'warning'
              ? 'bg-amber-50 border-amber-300 text-amber-900'
              : 'bg-blue-50 border-blue-300 text-blue-900'
          }`}
        >
          <span
            className={`material-symbols-outlined text-[20px] shrink-0 mt-0.5 ${
              toastMessage.type === 'success'
                ? 'text-emerald-600'
                : toastMessage.type === 'warning'
                ? 'text-amber-600'
                : 'text-blue-600'
            }`}
          >
            {toastMessage.type === 'success'
              ? 'check_circle'
              : toastMessage.type === 'warning'
              ? 'warning'
              : 'info'}
          </span>
          <div className="flex-1 text-xs">
            <h5 className="font-bold">{toastMessage.title}</h5>
            <p className="text-[11px] opacity-90 mt-0.5">{toastMessage.message}</p>
          </div>
          <button
            onClick={() => setToastMessage(null)}
            className="text-xs font-bold opacity-60 hover:opacity-100"
          >
            ✕
          </button>
        </div>
      )}

      {/* TOP SHORTCUT LINKS & LICENSE BAR */}
      <div>
        {!config.isLicensed && (
          <div className="mt-1 mb-2 bg-[#FEF3C7] border border-[#FDE68A] rounded-xl p-2.5 flex items-center justify-between shadow-2xs">
            <div className="flex items-center gap-2">
              <span className="material-symbols-outlined text-[#D97706] text-[18px] material-symbols-fill">
                timelapse
              </span>
              <p className="text-xs text-[#92400E]">
                <span className="font-bold">ટ્રાયલ:</span> {config.trialDaysLeft} દિવસ બાકી
              </p>
            </div>
            <button
              onClick={onOpenLicenseConsole}
              className="bg-[#D97706] text-white text-[11px] font-semibold px-2.5 py-1 rounded-lg active:scale-95 transition-all cursor-pointer"
            >
              એક્ટિવેટ કરો
            </button>
          </div>
        )}

        {/* 4 QUICK SHORTCUTS */}
        <div className="grid grid-cols-4 gap-1.5 mb-2.5">
          <button
            type="button"
            onClick={() => onOpenDedicatedQR(currentPayableAmount || 450)}
            className="p-1.5 rounded-xl bg-surface-container-lowest border border-outline-variant/70 flex flex-col items-center justify-center text-center hover:bg-surface-container active:scale-95 transition-all cursor-pointer shadow-2xs"
          >
            <span className="material-symbols-outlined text-primary text-[18px]">fullscreen</span>
            <span className="text-[9px] font-bold text-primary mt-0.5 leading-none">કસ્ટમર QR</span>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab && onNavigateTab('inventory')}
            className="p-1.5 rounded-xl bg-surface-container-lowest border border-outline-variant/70 flex flex-col items-center justify-center text-center hover:bg-surface-container active:scale-95 transition-all cursor-pointer shadow-2xs relative"
          >
            <span className="material-symbols-outlined text-secondary text-[18px]">
              inventory_2
            </span>
            <span className="text-[9px] font-bold text-primary mt-0.5 leading-none">ઇન્વેન્ટરી</span>
            <span className="absolute -top-1 -right-1 bg-secondary text-white text-[8px] font-bold px-1 rounded-full">
              {inventoryList.length}
            </span>
          </button>

          <button
            type="button"
            onClick={() => onNavigateTab && onNavigateTab('plans')}
            className="p-1.5 rounded-xl bg-surface-container-lowest border border-outline-variant/70 flex flex-col items-center justify-center text-center hover:bg-surface-container active:scale-95 transition-all cursor-pointer shadow-2xs"
          >
            <span className="material-symbols-outlined text-primary text-[18px]">account_balance</span>
            <span className="text-[9px] font-bold text-primary mt-0.5 leading-none">SBI ખાતું</span>
          </button>

          {isSuperAdmin || isAdmin ? (
            <button
              type="button"
              onClick={() => onNavigateTab && onNavigateTab('admin')}
              className={`p-1.5 rounded-xl border flex flex-col items-center justify-center text-center active:scale-95 transition-all cursor-pointer shadow-2xs ${
                isSuperAdmin ? 'bg-amber-50 border-amber-300' : 'bg-secondary/10 border-secondary'
              }`}
            >
              <span
                className={`material-symbols-outlined text-[18px] ${
                  isSuperAdmin ? 'text-amber-700' : 'text-secondary'
                }`}
              >
                {isSuperAdmin ? 'shield_person' : 'verified_user'}
              </span>
              <span className="text-[9px] font-bold text-primary mt-0.5 leading-none">
                {isSuperAdmin ? 'સુપર એડમિન' : 'એડમિન'}
              </span>
            </button>
          ) : (
            <button
              type="button"
              onClick={() => onNavigateTab && onNavigateTab('history')}
              className="p-1.5 rounded-xl bg-surface-container-lowest border border-outline-variant/70 flex flex-col items-center justify-center text-center hover:bg-surface-container active:scale-95 transition-all cursor-pointer shadow-2xs"
            >
              <span className="material-symbols-outlined text-primary text-[18px]">receipt_long</span>
              <span className="text-[9px] font-bold text-primary mt-0.5 leading-none">હિસ્ટ્રી</span>
            </button>
          )}
        </div>

        {/* ========================================================================= */}
        {/* PROMINENT "SELL (વેચાણ)" & "BUY (ખરીદી)" DEDICATED ACTION CENTER */}
        {/* ========================================================================= */}
        <div className="grid grid-cols-2 gap-2 mb-3">
          {/* 1. SELL (વેચાણ) BUTTON */}
          <button
            type="button"
            onClick={() => setActiveMode('sell')}
            className={`p-3 rounded-2xl border-2 flex items-center justify-between transition-all cursor-pointer shadow-xs active:scale-[0.98] ${
              activeMode === 'sell'
                ? 'bg-gradient-to-br from-emerald-600 to-teal-700 text-white border-emerald-500 shadow-md ring-2 ring-emerald-400/40'
                : 'bg-surface-container-lowest text-primary border-emerald-300/80 hover:bg-emerald-50/50'
            }`}
          >
            <div className="flex items-center gap-2.5">
              <div
                className={`w-10 h-10 rounded-xl flex items-center justify-center ${
                  activeMode === 'sell'
                    ? 'bg-white/20 text-white'
                    : 'bg-emerald-100 text-emerald-800'
                }`}
              >
                <span className="material-symbols-outlined text-[24px]">point_of_sale</span>
              </div>
              <div className="text-left leading-tight">
                <div className="font-bold text-sm flex items-center gap-1">
                  <span>વેચાણ (Sell)</span>
                  {cart.length > 0 && (
                    <span className="bg-amber-400 text-slate-900 font-extrabold text-[10px] px-1.5 rounded-full">
                      {cart.length}
                    </span>
                  )}
                </div>
                <div
                  className={`text-[10px] ${
                    activeMode === 'sell' ? 'text-white/80' : 'text-on-surface-variant'
                  }`}
                >
                  ઓટો પેમેન્ટ QR • સ્ટોક બાદ
                </div>
              </div>
            </div>
            <span className="material-symbols-outlined text-[18px] opacity-70">arrow_forward</span>
          </button>

          {/* 2. BUY (ખરીદી) BUTTON */}
          <button
            type="button"
            onClick={() => setIsBuyModalOpen(true)}
            className={`p-3 rounded-2xl border-2 flex items-center justify-between transition-all cursor-pointer shadow-xs active:scale-[0.98] ${
              activeMode === 'buy'
                ? 'bg-gradient-to-br from-blue-600 to-indigo-700 text-white border-blue-500 shadow-md ring-2 ring-blue-400/40'
                : 'bg-surface-container-lowest text-primary border-blue-300/80 hover:bg-blue-50/50'
            }`}
          >
            <div className="flex items-center gap-2.5">
              <div
                className={`w-10 h-10 rounded-xl flex items-center justify-center ${
                  activeMode === 'buy' ? 'bg-white/20 text-white' : 'bg-blue-100 text-blue-800'
                }`}
              >
                <span className="material-symbols-outlined text-[24px]">local_shipping</span>
              </div>
              <div className="text-left leading-tight">
                <div className="font-bold text-sm">ખરીદી (Buy)</div>
                <div
                  className={`text-[10px] ${
                    activeMode === 'buy' ? 'text-white/80' : 'text-on-surface-variant'
                  }`}
                >
                  માલ ખરીદો • સ્ટોક ઉમેરો
                </div>
              </div>
            </div>
            <span className="material-symbols-outlined text-[18px] opacity-70">add_box</span>
          </button>
        </div>

        {/* Secondary Sub-Toggle: [🛍️ વેચાણ બિલ (Sell Bill)] vs [🔢 ઝડપી કીપેડ (Quick Keypad)] */}
        <div className="flex bg-surface-container p-1 rounded-xl gap-1 mb-2">
          <button
            type="button"
            onClick={() => setActiveMode('sell')}
            className={`flex-1 py-1.5 rounded-lg text-xs font-bold flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
              activeMode === 'sell'
                ? 'bg-surface-container-lowest text-emerald-800 shadow-xs border border-emerald-200'
                : 'text-on-surface-variant hover:text-primary'
            }`}
          >
            <span className="material-symbols-outlined text-[16px]">receipt_long</span>
            <span>વેચાણ બિલ (Sell Bill POS)</span>
            {cart.length > 0 && (
              <span className="bg-emerald-600 text-white text-[9px] px-1.5 rounded-full font-bold">
                {cart.length}
              </span>
            )}
          </button>

          <button
            type="button"
            onClick={() => setActiveMode('keypad')}
            className={`flex-1 py-1.5 rounded-lg text-xs font-bold flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
              activeMode === 'keypad'
                ? 'bg-surface-container-lowest text-primary shadow-xs border border-outline-variant'
                : 'text-on-surface-variant hover:text-primary'
            }`}
          >
            <span className="material-symbols-outlined text-[16px]">dialpad</span>
            <span>ઝડપી કીપેડ (Quick Amount)</span>
          </button>
        </div>
      </div>

      {/* ========================================================================= */}
      {/* 1. SELL BILL POS WORKFLOW WITH AUTO PAYMENT QR CODE */}
      {/* ========================================================================= */}
      {activeMode === 'sell' && (
        <section className="flex-1 flex flex-col justify-between space-y-2 py-1">
          {/* SELL BILL ACTIONS HEADER */}
          <div className="bg-surface-container-lowest border border-outline-variant/70 rounded-2xl p-2.5 shadow-xs">
            <div className="flex items-center justify-between mb-2">
              <div className="flex items-center gap-1.5">
                <span className="material-symbols-outlined text-emerald-600 text-[18px]">
                  shopping_cart
                </span>
                <h3 className="font-bold text-xs text-primary">ગ્રાહક વેચાણ બિલ (Sell Bill)</h3>
                <span className="text-[10px] text-on-surface-variant">
                  ({cart.length} આઇટમ્સ, કુલ {totalCartUnits} નંગ)
                </span>
              </div>

              {/* Add Product Button */}
              <button
                type="button"
                onClick={() => setShowItemPicker(true)}
                className="bg-emerald-600 hover:bg-emerald-700 text-white text-[11px] font-bold px-3 py-1 rounded-xl shadow-xs flex items-center gap-1 active:scale-95 transition-all cursor-pointer"
              >
                <span className="material-symbols-outlined text-[14px]">add_circle</span>
                <span>+ આઇટમ ઉમેરો</span>
              </button>
            </div>

            {/* Bill Line Items Table / List */}
            {cart.length === 0 ? (
              <div className="p-4 border-2 border-dashed border-emerald-200 rounded-xl text-center bg-emerald-50/40">
                <span className="material-symbols-outlined text-3xl text-emerald-600/70 mb-1">
                  add_shopping_cart
                </span>
                <p className="font-bold text-xs text-emerald-950">વેચાણ બિલમાં કોઈ આઇટમ નથી</p>
                <p className="text-[11px] text-emerald-800/80 mt-0.5">
                  ઉપર <strong className="font-bold text-emerald-900">+ આઇટમ ઉમેરો</strong> બટન દબાવો
                  અથવા ઇન્વેન્ટરીમાંથી સિલેક્ટ કરો.
                </p>
                <button
                  type="button"
                  onClick={() => setShowItemPicker(true)}
                  className="mt-2.5 px-4 py-1.5 bg-emerald-600 text-white text-xs font-bold rounded-xl shadow-xs hover:bg-emerald-700 active:scale-95 cursor-pointer inline-flex items-center gap-1"
                >
                  <span className="material-symbols-outlined text-[15px]">inventory_2</span>
                  <span>ઇન્વેન્ટરી આઇટમ્સ પસંદ કરો</span>
                </button>
              </div>
            ) : (
              <div className="space-y-1.5 max-h-[170px] overflow-y-auto pr-1">
                {cart.map((entry) => (
                  <div
                    key={entry.item.id}
                    className="p-2 bg-surface-container-low rounded-xl border border-outline-variant/60 flex items-center justify-between gap-2 shadow-2xs"
                  >
                    <div className="min-w-0 flex-1">
                      <h4 className="font-bold text-xs text-primary truncate leading-tight">
                        {entry.item.name}
                      </h4>
                      <div className="text-[10px] text-on-surface-variant flex items-center gap-1 mt-0.5">
                        <span className="text-emerald-700 font-bold">
                          ₹{entry.item.sellingPrice}
                        </span>
                        <span>/ {entry.item.unit}</span>
                        <span>•</span>
                        <span className="text-outline">
                          સ્ટોક: {entry.item.stockQuantity} {entry.item.unit}
                        </span>
                      </div>
                    </div>

                    {/* Quantity Adjustment Buttons */}
                    <div className="flex items-center gap-1 shrink-0">
                      <div className="flex items-center bg-white border border-outline-variant rounded-lg p-0.5 shadow-2xs">
                        <button
                          type="button"
                          onClick={() => handleDecreaseCartItem(entry.item.id)}
                          className="w-6 h-6 rounded bg-surface-container flex items-center justify-center font-bold text-xs text-primary active:scale-95 cursor-pointer"
                        >
                          -
                        </button>
                        <span className="w-7 text-center font-bold text-xs text-primary">
                          {entry.qty}
                        </span>
                        <button
                          type="button"
                          onClick={() => handleAddItemToCart(entry.item)}
                          className="w-6 h-6 rounded bg-emerald-600 text-white flex items-center justify-center font-bold text-xs active:scale-95 cursor-pointer"
                        >
                          +
                        </button>
                      </div>

                      {/* Line Subtotal */}
                      <div className="w-14 text-right font-bold text-xs text-emerald-800">
                        ₹{(entry.item.sellingPrice * entry.qty).toLocaleString('en-IN')}
                      </div>

                      {/* Remove Button */}
                      <button
                        type="button"
                        onClick={() => handleRemoveFromCart(entry.item.id)}
                        className="w-6 h-6 rounded-full text-outline hover:text-error flex items-center justify-center active:scale-90 cursor-pointer"
                      >
                        ✕
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {/* Bill Subtotal Bar */}
            {cart.length > 0 && (
              <div className="mt-2 pt-2 border-t border-outline-variant/60 flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setCart([])}
                    className="text-[10px] text-error font-semibold underline cursor-pointer"
                  >
                    બિલ ખાલી કરો (Clear)
                  </button>
                </div>
                <div className="text-right">
                  <span className="text-[11px] text-on-surface-variant font-medium">
                    કુલ બિલ રકમ:{' '}
                  </span>
                  <strong className="text-base text-emerald-800 font-headline-sm font-bold">
                    ₹{sellBillTotal.toLocaleString('en-IN')}
                  </strong>
                </div>
              </div>
            )}
          </div>

          {/* ========================================================================= */}
          {/* AUTO PAYMENT QR CODE (Directly generated from Sell Bill Amount) */}
          {/* ========================================================================= */}
          <div className="bg-surface-container-lowest border-2 border-emerald-500 rounded-2xl p-3 shadow-md relative overflow-hidden flex flex-col items-center text-center">
            <div className="w-full flex items-center justify-between border-b border-emerald-100 pb-1.5 mb-2">
              <div className="flex items-center gap-1">
                <span className="material-symbols-outlined text-emerald-600 text-[18px]">
                  qr_code_2
                </span>
                <span className="font-bold text-xs text-emerald-950">
                  ઓટો પેમેન્ટ QR કોડ (Auto Payment QR)
                </span>
              </div>
              <span className="text-[10px] bg-emerald-100 text-emerald-800 font-bold px-2 py-0.5 rounded-full flex items-center gap-1">
                <span className="material-symbols-outlined text-[11px]">timer</span>
                {formatTimer(timeLeft)}
              </span>
            </div>

            {/* Dynamic QR Display */}
            {sellBillTotal > 0 ? (
              <div className="w-full flex flex-col sm:flex-row items-center justify-center gap-3">
                <div className="bg-white p-2 border border-emerald-300 rounded-xl shadow-xs relative">
                  <QRCodeDisplay
                    upiId={config.upiId}
                    payeeName={config.shopName}
                    amount={sellBillTotal}
                    size={160}
                  />
                  <div className="text-[9px] font-bold text-center mt-1 text-slate-700">
                    સ્કેન કરીને ચૂકવો
                  </div>
                </div>

                <div className="flex flex-col items-center sm:items-start text-center sm:text-left leading-tight">
                  <span className="text-[11px] text-on-surface-variant font-medium">
                    ચુકવવાપાત્ર કુલ રકમ:
                  </span>
                  <div className="text-3xl font-extrabold text-emerald-700 font-headline-sm my-0.5">
                    ₹{sellBillTotal.toLocaleString('en-IN')}
                  </div>
                  <span className="text-[10px] font-mono text-outline font-semibold">
                    UPI: {config.upiId}
                  </span>
                  <p className="text-[10px] text-emerald-900/80 mt-1 font-medium max-w-[180px]">
                    ગ્રાહક PhonePe, GPay, Paytm કે BHIM થી સ્કેન કરીને સીધા ચૂકવી શકે છે.
                  </p>

                  <div className="flex items-center gap-1 mt-2">
                    <span className="px-1.5 py-0.5 rounded bg-slate-100 text-[9px] font-bold text-slate-700">
                      GPay
                    </span>
                    <span className="px-1.5 py-0.5 rounded bg-slate-100 text-[9px] font-bold text-slate-700">
                      PhonePe
                    </span>
                    <span className="px-1.5 py-0.5 rounded bg-slate-100 text-[9px] font-bold text-slate-700">
                      Paytm
                    </span>
                    <span className="px-1.5 py-0.5 rounded bg-slate-100 text-[9px] font-bold text-slate-700">
                      BHIM
                    </span>
                  </div>
                </div>
              </div>
            ) : (
              <div className="py-6 flex flex-col items-center text-center text-on-surface-variant">
                <span className="material-symbols-outlined text-4xl text-outline mb-1">
                  qr_code_scanner
                </span>
                <p className="font-bold text-xs text-primary">બિલ મુજબ ઓટો QR કોડ અહીં બનશે</p>
                <p className="text-[11px] text-outline mt-0.5 max-w-xs">
                  વેચાણ બિલમાં આઇટમ્સ ઉમેરો એટલે તે રકમનો ડાયનેમિક પેમેન્ટ QR કોડ અહીં આપોઆપ બની જશે.
                </p>
              </div>
            )}

            {/* ACTION BUTTONS FOR SELL COMPLETION */}
            <div className="w-full mt-3 grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => handleCompleteSale('UPI')}
                disabled={sellBillTotal <= 0}
                className={`py-2.5 px-3 rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 shadow-sm active:scale-95 transition-all cursor-pointer ${
                  sellBillTotal > 0
                    ? 'bg-emerald-600 hover:bg-emerald-700 text-white'
                    : 'bg-surface-container text-outline cursor-not-allowed opacity-60'
                }`}
              >
                <span className="material-symbols-outlined text-[18px]">verified</span>
                <span>ચુકવણી પ્રાપ્ત થઈ (Paid)</span>
              </button>

              <button
                type="button"
                onClick={() => handleCompleteSale('Cash')}
                disabled={sellBillTotal <= 0}
                className={`py-2.5 px-3 rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 shadow-sm active:scale-95 transition-all cursor-pointer ${
                  sellBillTotal > 0
                    ? 'bg-surface-container-high hover:bg-surface-container-highest text-primary border border-outline-variant'
                    : 'bg-surface-container text-outline cursor-not-allowed opacity-60'
                }`}
              >
                <span className="material-symbols-outlined text-[18px]">payments</span>
                <span>રોકડ વેચાણ (Cash)</span>
              </button>
            </div>
          </div>
        </section>
      )}

      {/* ========================================================================= */}
      {/* 2. QUICK KEYPAD WORKFLOW (Direct loose amount entry) */}
      {/* ========================================================================= */}
      {activeMode === 'keypad' && (
        <section className="flex-1 flex flex-col justify-between py-1">
          {/* Keypad Amount Display Card */}
          <div className="w-full bg-surface-container-lowest border-2 border-primary rounded-2xl p-3 shadow-xs relative overflow-hidden flex flex-col items-center justify-center min-h-[90px] mb-2">
            <div className="absolute top-0 left-0 w-full h-1 bg-primary"></div>
            <span className="text-[11px] text-on-surface-variant mb-0.5 font-medium">
              ઝડપી રકમ દાખલ કરો (Enter Amount)
            </span>
            <div className="flex items-baseline justify-center gap-1.5 w-full">
              <span className="text-2xl text-on-surface-variant font-bold leading-none select-none">
                ₹
              </span>
              <span className="text-3xl text-primary font-bold tracking-tight leading-none font-headline-sm">
                {parseInt(keypadAmount || '0', 10).toLocaleString('en-IN')}
              </span>
              <span className="w-[3px] h-7 bg-primary animate-blink rounded-full inline-block ml-0.5 -mb-0.5"></span>
            </div>
          </div>

          {/* Quick Preset Amount Tags */}
          <div className="grid grid-cols-4 gap-2 w-full mb-2">
            {[50, 100, 200, 500].map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => {
                  const cur = parseInt(keypadAmount || '0', 10);
                  setKeypadAmount((cur + preset).toString());
                }}
                className="bg-surface-container-lowest border border-outline-variant rounded-xl py-2 px-1 text-center font-bold text-xs text-primary hover:bg-surface-container active:scale-95 transition-all cursor-pointer shadow-2xs"
              >
                +₹{preset}
              </button>
            ))}
          </div>

          {/* 3x4 Tactile Grid Keypad */}
          <div className="grid grid-cols-3 gap-2 w-full mb-2">
            {['1', '2', '3', '4', '5', '6', '7', '8', '9'].map((digit) => (
              <button
                key={digit}
                type="button"
                onClick={() => handleAppendNum(digit)}
                className="h-12 bg-surface-container-lowest border border-outline-variant rounded-xl flex items-center justify-center text-primary active:scale-95 text-xl font-bold hover:bg-surface-container transition-all cursor-pointer shadow-2xs"
              >
                {digit}
              </button>
            ))}
            <button
              type="button"
              onClick={handleClearKeypad}
              className="h-12 bg-surface-container border border-outline-variant rounded-xl flex flex-col items-center justify-center text-primary active:scale-95 hover:bg-surface-container-high transition-all cursor-pointer"
            >
              <span className="font-bold text-base leading-none">C</span>
              <span className="text-[8px] mt-0.5">સાફ કરો</span>
            </button>
            <button
              type="button"
              onClick={() => handleAppendNum('0')}
              className="h-12 bg-surface-container-lowest border border-outline-variant rounded-xl flex items-center justify-center text-primary active:scale-95 text-xl font-bold hover:bg-surface-container transition-all cursor-pointer shadow-2xs"
            >
              0
            </button>
            <button
              type="button"
              onClick={handleBackspace}
              className="h-12 bg-surface-container border border-outline-variant rounded-xl flex items-center justify-center text-primary active:scale-95 hover:bg-surface-container-high transition-all cursor-pointer"
            >
              <span className="material-symbols-outlined text-[22px]">backspace</span>
            </button>
          </div>

          {/* Generate QR Button for Keypad */}
          <button
            type="button"
            onClick={() => {
              if (parseInt(keypadAmount || '0', 10) > 0) {
                setShowQRModal(true);
              }
            }}
            className="w-full h-13 bg-secondary text-white rounded-xl flex items-center justify-center gap-2.5 border-b-4 border-[#059669] shadow-md hover:bg-[#007f4e] active:translate-y-0.5 active:border-b-0 active:scale-[0.99] transition-all cursor-pointer"
          >
            <span className="material-symbols-outlined text-[24px]">qr_code_2</span>
            <div className="flex flex-col items-start text-left leading-tight">
              <span className="font-bold text-white text-sm font-headline-sm">
                QR કોડ બનાવો (Generate QR)
              </span>
              <span className="text-[10px] text-white/90">
                ₹{parseInt(keypadAmount || '0', 10).toLocaleString('en-IN')} માટે ડાયનેમિક QR
              </span>
            </div>
          </button>
        </section>
      )}

      {/* ========================================================================= */}
      {/* 3. PRODUCT PICKER MODAL (For Sell Bill) */}
      {/* ========================================================================= */}
      {showItemPicker && (
        <div className="fixed inset-0 z-50 bg-primary/70 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4 animate-in fade-in">
          <div className="w-full max-w-md bg-surface-container-lowest rounded-t-3xl sm:rounded-2xl border-t-4 border-emerald-600 p-4 shadow-2xl flex flex-col max-h-[85vh]">
            <div className="flex justify-between items-center pb-2 border-b border-outline-variant/50">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-emerald-600">inventory_2</span>
                <div>
                  <h3 className="font-bold text-sm text-primary">વેચાણ માટે આઇટમ પસંદ કરો</h3>
                  <p className="text-[10px] text-on-surface-variant">
                    ક્લિક કરીને સીધા ગ્રાહક બિલમાં ઉમેરો
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setShowItemPicker(false)}
                className="w-7 h-7 rounded-full bg-surface-container flex items-center justify-center text-on-surface-variant hover:text-primary cursor-pointer"
              >
                ✕
              </button>
            </div>

            {/* Search and Category Filters */}
            <div className="pt-2 pb-1 space-y-2">
              <div className="relative">
                <span className="material-symbols-outlined absolute left-2.5 top-2.5 text-outline text-[18px]">
                  search
                </span>
                <input
                  type="text"
                  value={pickerSearch}
                  onChange={(e) => setPickerSearch(e.target.value)}
                  placeholder="પ્રોડક્ટનું નામ શોધો..."
                  className="w-full pl-8 pr-3 py-1.5 text-xs bg-surface-container border border-outline-variant rounded-xl focus:outline-none focus:border-emerald-600"
                />
              </div>

              {/* Category Pills */}
              <div className="flex gap-1 overflow-x-auto no-scrollbar py-0.5">
                {distinctCategories.map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setPickerCategory(cat)}
                    className={`px-2.5 py-1 rounded-full text-[11px] font-semibold shrink-0 cursor-pointer transition-all ${
                      pickerCategory === cat
                        ? 'bg-emerald-600 text-white shadow-2xs font-bold'
                        : 'bg-surface-container text-on-surface-variant hover:bg-surface-container-high'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            {/* Product List */}
            <div className="flex-1 overflow-y-auto space-y-2 py-2">
              {filteredPickerItems.length === 0 ? (
                <div className="py-8 text-center text-on-surface-variant">
                  <span className="material-symbols-outlined text-3xl text-outline">search_off</span>
                  <p className="text-xs font-bold text-primary mt-1">કોઈ પ્રોડક્ટ મળી નથી</p>
                  <p className="text-[10px] text-outline">બીજો શબ્દ શોધો અથવા નવી આઇટમ ખરીદો.</p>
                </div>
              ) : (
                filteredPickerItems.map((item) => {
                  const cartEntry = cart.find((c) => c.item.id === item.id);
                  return (
                    <div
                      key={item.id}
                      className="p-2.5 bg-surface-container-low rounded-xl border border-outline-variant/60 flex items-center justify-between gap-2 shadow-2xs hover:border-emerald-300 transition-all"
                    >
                      <div className="min-w-0 flex-1">
                        <h4 className="font-bold text-xs text-primary leading-tight truncate">
                          {item.name}
                        </h4>
                        <div className="text-[11px] text-on-surface-variant flex items-center gap-1.5 mt-0.5">
                          <strong className="text-emerald-700">₹{item.sellingPrice}</strong>
                          <span>/ {item.unit}</span>
                          <span>•</span>
                          <span
                            className={
                              item.stockQuantity < 5
                                ? 'text-amber-700 font-bold'
                                : 'text-slate-600'
                            }
                          >
                            સ્ટોક: {item.stockQuantity} {item.unit}
                          </span>
                        </div>
                      </div>

                      <div className="flex items-center gap-1.5 shrink-0">
                        {cartEntry ? (
                          <div className="flex items-center gap-1 bg-white p-1 rounded-lg border border-emerald-300 shadow-2xs">
                            <button
                              type="button"
                              onClick={() => handleDecreaseCartItem(item.id)}
                              className="w-6 h-6 rounded bg-surface-container font-bold text-xs flex items-center justify-center cursor-pointer"
                            >
                              -
                            </button>
                            <span className="font-bold text-xs px-1 text-emerald-800">
                              {cartEntry.qty}
                            </span>
                            <button
                              type="button"
                              onClick={() => handleAddItemToCart(item)}
                              className="w-6 h-6 rounded bg-emerald-600 text-white font-bold text-xs flex items-center justify-center cursor-pointer"
                            >
                              +
                            </button>
                          </div>
                        ) : (
                          <button
                            type="button"
                            onClick={() => handleAddItemToCart(item)}
                            className="px-3 py-1 bg-emerald-600 text-white font-bold text-xs rounded-lg active:scale-95 shadow-2xs hover:bg-emerald-700 flex items-center gap-1 cursor-pointer"
                          >
                            <span>+ બિલમાં ઉમેરો</span>
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            {/* Modal Footer */}
            <div className="pt-2 border-t border-outline-variant/50 flex items-center justify-between">
              <div>
                <span className="text-[10px] text-on-surface-variant block">બિલ રકમ:</span>
                <strong className="text-base text-emerald-800 font-headline-sm font-bold">
                  ₹{sellBillTotal.toLocaleString('en-IN')}
                </strong>
              </div>
              <button
                type="button"
                onClick={() => setShowItemPicker(false)}
                className="px-5 py-2 bg-emerald-600 text-white font-bold text-xs rounded-xl shadow-xs active:scale-95 hover:bg-emerald-700 cursor-pointer"
              >
                બિલ જુઓ ({cart.length} આઇટમ્સ)
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* 4. BUY (ખરીદી / STOCK IN) MODAL */}
      {/* ========================================================================= */}
      {isBuyModalOpen && (
        <div className="fixed inset-0 z-50 bg-primary/70 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4 animate-in fade-in">
          <div className="w-full max-w-md bg-surface-container-lowest rounded-t-3xl sm:rounded-2xl border-t-4 border-blue-600 p-4 shadow-2xl flex flex-col max-h-[90vh]">
            <div className="flex justify-between items-center pb-2 border-b border-outline-variant/50">
              <div className="flex items-center gap-2">
                <div className="w-8 h-8 rounded-lg bg-blue-100 text-blue-800 flex items-center justify-center">
                  <span className="material-symbols-outlined text-[20px]">local_shipping</span>
                </div>
                <div>
                  <h3 className="font-bold text-sm text-primary">માલ ખરીદી & સ્ટોક ઉમેરો (Buy)</h3>
                  <p className="text-[10px] text-on-surface-variant">
                    સપ્લાયર પાસેથી ખરીદેલા માલનો સ્ટોક વધારો
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setIsBuyModalOpen(false)}
                className="w-7 h-7 rounded-full bg-surface-container flex items-center justify-center text-on-surface-variant hover:text-primary cursor-pointer"
              >
                ✕
              </button>
            </div>

            {/* Toggle: Existing Inventory Item vs Brand New Item */}
            <div className="flex bg-surface-container p-1 rounded-xl gap-1 my-2.5">
              <button
                type="button"
                onClick={() => setBuyMode('existing')}
                className={`flex-1 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                  buyMode === 'existing'
                    ? 'bg-surface-container-lowest text-blue-800 shadow-2xs border border-blue-200'
                    : 'text-on-surface-variant hover:text-primary'
                }`}
              >
                હાલની ઇન્વેન્ટરી આઇટમ
              </button>
              <button
                type="button"
                onClick={() => setBuyMode('new')}
                className={`flex-1 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                  buyMode === 'new'
                    ? 'bg-surface-container-lowest text-blue-800 shadow-2xs border border-blue-200'
                    : 'text-on-surface-variant hover:text-primary'
                }`}
              >
                + નવી પ્રોડક્ટ ખરીદો
              </button>
            </div>

            <div className="flex-1 overflow-y-auto space-y-3 pr-1 py-1">
              {/* IF EXISTING ITEM */}
              {buyMode === 'existing' ? (
                <div className="space-y-2">
                  <label className="text-xs font-bold text-primary block">
                    પ્રોડક્ટ પસંદ કરો (Select Product):
                  </label>

                  {/* Quick Filter Search */}
                  <input
                    type="text"
                    value={buySearch}
                    onChange={(e) => setBuySearch(e.target.value)}
                    placeholder="શોધો..."
                    className="w-full px-3 py-1.5 text-xs bg-surface-container border border-outline-variant rounded-xl focus:outline-none focus:border-blue-600 mb-1"
                  />

                  {/* Dropdown / Selection List */}
                  <select
                    value={buySelectedItemId}
                    onChange={(e) => handleSelectBuyItem(e.target.value)}
                    className="w-full px-3 py-2 text-xs bg-surface-container-lowest border-2 border-blue-300 rounded-xl font-bold text-primary focus:outline-none focus:border-blue-600"
                  >
                    {inventoryList
                      .filter((i) =>
                        !buySearch ? true : i.name.toLowerCase().includes(buySearch.toLowerCase())
                      )
                      .map((item) => (
                        <option key={item.id} value={item.id}>
                          {item.name} (હાલનો સ્ટોક: {item.stockQuantity} {item.unit})
                        </option>
                      ))}
                  </select>

                  {/* Current Stock Banner */}
                  {selectedBuyItem && (
                    <div className="p-2 bg-blue-50 border border-blue-200 rounded-xl flex items-center justify-between text-xs text-blue-900">
                      <div>
                        <span className="font-bold">{selectedBuyItem.name}</span>
                        <div className="text-[10px] text-blue-700">
                          કેટેગરી: {selectedBuyItem.category} • યુનિટ: {selectedBuyItem.unit}
                        </div>
                      </div>
                      <div className="text-right">
                        <span className="text-[10px] block">હાલનો સ્ટોક:</span>
                        <strong className="text-sm font-bold text-blue-900">
                          {selectedBuyItem.stockQuantity} {selectedBuyItem.unit}
                        </strong>
                      </div>
                    </div>
                  )}
                </div>
              ) : (
                /* IF BRAND NEW ITEM */
                <div className="space-y-2">
                  <div>
                    <label className="text-xs font-bold text-primary block mb-0.5">
                      નવી પ્રોડક્ટનું નામ (Product Name): *
                    </label>
                    <input
                      type="text"
                      value={newBuyItemName}
                      onChange={(e) => setNewBuyItemName(e.target.value)}
                      placeholder="દા.ત. અમૂલ ગોલ્ડ દૂધ 1 લીટર"
                      className="w-full px-3 py-2 text-xs bg-surface-container border border-outline-variant rounded-xl focus:outline-none focus:border-blue-600 font-semibold"
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <label className="text-[11px] font-bold text-primary block mb-0.5">
                        કેટેગરી:
                      </label>
                      <input
                        type="text"
                        value={newBuyCategory}
                        onChange={(e) => setNewBuyCategory(e.target.value)}
                        className="w-full px-2.5 py-1.5 text-xs bg-surface-container border border-outline-variant rounded-xl"
                      />
                    </div>
                    <div>
                      <label className="text-[11px] font-bold text-primary block mb-0.5">
                        યુનિટ:
                      </label>
                      <input
                        type="text"
                        value={newBuyUnit}
                        onChange={(e) => setNewBuyUnit(e.target.value)}
                        className="w-full px-2.5 py-1.5 text-xs bg-surface-container border border-outline-variant rounded-xl"
                      />
                    </div>
                  </div>
                </div>
              )}

              {/* PURCHASE QUANTITY INPUT */}
              <div>
                <div className="flex items-center justify-between mb-1">
                  <label className="text-xs font-bold text-primary">
                    ખરીદી જથ્થો (Purchase Quantity): *
                  </label>
                  <span className="text-[10px] text-blue-700 font-bold">
                    +{buyQty} {selectedBuyItem?.unit || newBuyUnit}
                  </span>
                </div>
                <div className="flex items-center gap-2">
                  <input
                    type="number"
                    min="1"
                    value={buyQty}
                    onChange={(e) => setBuyQty(Math.max(1, parseInt(e.target.value || '1', 10)))}
                    className="flex-1 px-3 py-2 text-base font-bold text-primary bg-surface-container border-2 border-blue-400 rounded-xl text-center"
                  />
                  <div className="flex gap-1 shrink-0">
                    {[5, 10, 25, 50, 100].map((pill) => (
                      <button
                        key={pill}
                        type="button"
                        onClick={() => setBuyQty((prev) => prev + pill)}
                        className="px-2 py-1.5 bg-blue-100 hover:bg-blue-200 text-blue-900 rounded-lg text-xs font-bold active:scale-95 cursor-pointer"
                      >
                        +{pill}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              {/* COST PRICE & SELLING PRICE */}
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="text-[11px] font-bold text-primary block mb-0.5">
                    ખરીદ ભાવ (Cost Price ₹ / unit):
                  </label>
                  <input
                    type="number"
                    min="0"
                    value={buyCostPrice}
                    onChange={(e) =>
                      setBuyCostPrice(Math.max(0, parseFloat(e.target.value || '0')))
                    }
                    className="w-full px-3 py-1.5 text-xs font-bold text-primary bg-surface-container border border-outline-variant rounded-xl"
                  />
                </div>
                <div>
                  <label className="text-[11px] font-bold text-primary block mb-0.5">
                    નવો વેચાણ ભાવ (Selling Price ₹):
                  </label>
                  <input
                    type="number"
                    min="0"
                    value={buySellingPrice}
                    onChange={(e) =>
                      setBuySellingPrice(Math.max(0, parseFloat(e.target.value || '0')))
                    }
                    className="w-full px-3 py-1.5 text-xs font-bold text-emerald-800 bg-surface-container border border-outline-variant rounded-xl"
                  />
                </div>
              </div>

              {/* SUPPLIER NAME */}
              <div>
                <label className="text-[11px] font-bold text-primary block mb-0.5">
                  સપ્લાયર / પાર્ટીનું નામ (Supplier Name):
                </label>
                <input
                  type="text"
                  value={buySupplierName}
                  onChange={(e) => setBuySupplierName(e.target.value)}
                  placeholder="દા.ત. અમૂલ ડેપો / રાજ હોલસેલર"
                  className="w-full px-3 py-1.5 text-xs bg-surface-container border border-outline-variant rounded-xl"
                />
              </div>

              {/* CALCULATION SUMMARY CARD */}
              <div className="p-3 bg-gradient-to-r from-blue-50 to-indigo-50 border border-blue-200 rounded-xl space-y-1 text-xs">
                <div className="flex justify-between text-blue-900">
                  <span>કુલ ખરીદી રકમ:</span>
                  <strong>₹{(buyQty * buyCostPrice).toLocaleString('en-IN')}</strong>
                </div>
                <div className="flex justify-between text-blue-800 text-[11px]">
                  <span>સ્ટોક વધારો:</span>
                  <strong>
                    {selectedBuyItem ? selectedBuyItem.stockQuantity : 0} ➡️{' '}
                    <span className="text-emerald-700 font-extrabold">
                      {(selectedBuyItem ? selectedBuyItem.stockQuantity : 0) + buyQty}
                    </span>{' '}
                    {selectedBuyItem?.unit || newBuyUnit}
                  </strong>
                </div>
              </div>
            </div>

            {/* Modal Actions */}
            <div className="pt-3 border-t border-outline-variant/50 flex items-center gap-2">
              <button
                type="button"
                onClick={() => setIsBuyModalOpen(false)}
                className="flex-1 py-2.5 bg-surface-container text-on-surface-variant font-bold text-xs rounded-xl active:scale-95 cursor-pointer"
              >
                રદ કરો
              </button>
              <button
                type="button"
                onClick={handleConfirmPurchase}
                className="flex-2 py-2.5 bg-blue-600 hover:bg-blue-700 text-white font-bold text-xs rounded-xl shadow-md flex items-center justify-center gap-1.5 active:scale-95 cursor-pointer"
              >
                <span className="material-symbols-outlined text-[18px]">add_task</span>
                <span>ખરીદી કન્ફર્મ & સ્ટોક ઉમેરો</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* 5. DYNAMIC FULLSCREEN QR MODAL */}
      {/* ========================================================================= */}
      {showQRModal && (
        <div className="fixed inset-0 z-50 bg-primary/70 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="w-full max-w-sm bg-surface-container-lowest rounded-t-3xl sm:rounded-2xl border-t-4 border-secondary p-5 shadow-2xl flex flex-col items-center text-center animate-in slide-in-from-bottom-8">
            <div className="flex justify-between items-center w-full mb-2">
              <div className="flex items-center gap-1.5">
                <span className="material-symbols-outlined text-secondary material-symbols-fill">
                  verified_user
                </span>
                <span className="font-headline-sm text-headline-sm font-bold text-primary">
                  {config.shopName}
                </span>
              </div>
              <button
                type="button"
                onClick={() => setShowQRModal(false)}
                className="w-8 h-8 rounded-full bg-surface-container flex items-center justify-center text-on-surface-variant hover:text-primary cursor-pointer"
              >
                <span className="material-symbols-outlined text-[20px]">close</span>
              </button>
            </div>

            <p className="text-xs text-on-surface-variant mb-1 font-medium">
              ગ્રાહકને સ્કેન કરવા માટે કહો
            </p>
            <div className="text-3xl font-bold text-primary mb-2 font-headline-sm">
              ₹ {currentPayableAmount.toLocaleString('en-IN')}
            </div>

            {/* QR Frame */}
            <div className="w-[200px] h-[200px] bg-white p-2 border-2 border-primary rounded-xl flex flex-col items-center justify-center relative shadow-sm">
              <QRCodeDisplay
                upiId={config.upiId}
                payeeName={config.shopName}
                amount={currentPayableAmount}
                size={170}
              />
              <div className="absolute bottom-2 bg-secondary text-white text-[10px] font-bold px-2 py-0.5 rounded-full flex items-center gap-1 shadow-sm">
                <span className="material-symbols-outlined text-[12px]">timer</span>{' '}
                {formatTimer(timeLeft)}
              </div>
            </div>

            <div className="mt-2 text-[11px] font-mono font-semibold text-on-surface-variant">
              UPI ID: {config.upiId}
            </div>

            <div className="w-full mt-3 flex flex-col gap-2">
              <button
                type="button"
                onClick={() => handleCompleteSale('UPI')}
                className="w-full py-2.5 bg-secondary text-white rounded-xl font-bold text-xs flex items-center justify-center gap-1.5 active:scale-95 shadow-sm cursor-pointer"
              >
                <span className="material-symbols-outlined text-[18px]">check_circle</span>
                <span>પેમેન્ટ મળ્યું (Confirm Payment)</span>
              </button>
              <button
                type="button"
                onClick={() => setShowQRModal(false)}
                className="w-full py-2 bg-surface-container text-on-surface-variant font-bold text-xs rounded-xl active:scale-95 cursor-pointer"
              >
                બંધ કરો
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* 6. BILL RECEIPT PREVIEW MODAL */}
      {/* ========================================================================= */}
      {showReceiptModal && lastCompletedBill && (
        <div className="fixed inset-0 z-50 bg-primary/70 backdrop-blur-xs flex items-center justify-center p-3">
          <div className="w-full max-w-sm bg-white rounded-2xl border-2 border-emerald-500 p-4 shadow-2xl flex flex-col text-slate-900 animate-in zoom-in-95">
            {/* Receipt Header */}
            <div className="text-center border-b pb-2 mb-2">
              <div className="w-9 h-9 rounded-full bg-emerald-100 text-emerald-800 flex items-center justify-center mx-auto mb-1">
                <span className="material-symbols-outlined text-[20px]">check</span>
              </div>
              <h3 className="font-extrabold text-sm text-slate-900">{config.shopName}</h3>
              <p className="text-[10px] text-slate-500 font-mono">
                બિલ #{lastCompletedBill.billNo} • {lastCompletedBill.date} {lastCompletedBill.time}
              </p>
              <div className="mt-1 inline-block px-2 py-0.5 bg-emerald-50 text-emerald-800 text-[10px] font-bold rounded-full">
                ચુકવણી: {lastCompletedBill.paymentMode} (સફળ)
              </div>
            </div>

            {/* Itemized Table */}
            {lastCompletedBill.items.length > 0 && (
              <div className="space-y-1 text-xs border-b pb-2 mb-2 max-h-[140px] overflow-y-auto">
                <div className="flex justify-between font-bold text-[11px] text-slate-500 pb-0.5">
                  <span>આઇટમ</span>
                  <span className="w-12 text-center">જથ્થો</span>
                  <span className="w-14 text-right">રકમ</span>
                </div>
                {lastCompletedBill.items.map((it, idx) => (
                  <div key={idx} className="flex justify-between text-[11px]">
                    <span className="truncate pr-1 font-medium">{it.name}</span>
                    <span className="w-12 text-center text-slate-600">x{it.qty}</span>
                    <span className="w-14 text-right font-bold">
                      ₹{(it.price * it.qty).toLocaleString('en-IN')}
                    </span>
                  </div>
                ))}
              </div>
            )}

            {/* Total */}
            <div className="flex justify-between items-center font-extrabold text-sm border-b pb-2 mb-3">
              <span>કુલ પ્રાપ્ત રકમ:</span>
              <span className="text-emerald-700 text-base">
                ₹{lastCompletedBill.total.toLocaleString('en-IN')}
              </span>
            </div>

            {/* Stock Confirmation */}
            <div className="p-2 bg-emerald-50 rounded-xl text-[10px] text-emerald-900 font-semibold mb-3 flex items-center gap-1.5">
              <span className="material-symbols-outlined text-[16px] text-emerald-700">
                inventory
              </span>
              <span>આ બિલની તમામ આઇટમ્સનો સ્ટોક ઇન્વેન્ટરીમાંથી બાદ થઈ ગયો છે.</span>
            </div>

            {/* Close Button */}
            <button
              type="button"
              onClick={() => setShowReceiptModal(false)}
              className="w-full py-2.5 bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs rounded-xl shadow-xs active:scale-95 cursor-pointer"
            >
              નવું વેચાણ શરૂ કરો (New Sale)
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
