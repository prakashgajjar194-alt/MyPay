import React, { useState, useEffect } from 'react';
import {
  collection,
  onSnapshot,
  doc,
  setDoc,
  deleteDoc,
  updateDoc,
} from 'firebase/firestore';
import { db } from '../services/firebase';
import { InventoryItem, MerchantConfig } from '../types';
import { MyPayLogo } from './MyPayLogo';
import {
  STORE_TYPES,
  getStoreTypeById,
  getStoreTypeFromCategory,
  StoreProductTemplate,
} from '../data/storeTypes';
import { useLanguage } from '../context/LanguageContext';

interface InventoryScreenProps {
  config: MerchantConfig;
  onBack?: () => void;
  onSellInPOS?: (item: InventoryItem) => void;
  onTriggerSoundboxBanner: (msg: string) => void;
}

const STORAGE_KEY_INVENTORY = 'mypay_inventory_v1';

export const INITIAL_INVENTORY_ITEMS: InventoryItem[] = [
  {
    id: 'item-demo-1',
    name: 'અમૂલ તાઝા દૂધ (Amul Taaza Milk 500ml)',
    category: 'દૂધ અને ડેરી (Milk & Dairy)',
    sellingPrice: 27,
    costPrice: 24,
    stockQuantity: 24,
    unit: 'પેકેટ (Pkt)',
    lowStockThreshold: 6,
    barcode: 'MP-8901262',
    updatedAt: new Date().toISOString().slice(0, 10),
  },
  {
    id: 'item-demo-2',
    name: 'ઉત્તમ ઘઉંનો લોટ (Wheat Flour 10kg)',
    category: 'અનાજ અને કઠોળ (Grains & Pulses)',
    sellingPrice: 380,
    costPrice: 340,
    stockQuantity: 14,
    unit: 'થેલી / બોરી (Bag)',
    lowStockThreshold: 4,
    barcode: 'MP-4920101',
    updatedAt: new Date().toISOString().slice(0, 10),
  },
];

export const InventoryScreen: React.FC<InventoryScreenProps> = ({
  config,
  onBack,
  onSellInPOS,
  onTriggerSoundboxBanner,
}) => {
  const { t } = useLanguage();

  // Resolve active store type from merchant registration
  const activeStoreDef = config.storeType
    ? getStoreTypeById(config.storeType)
    : getStoreTypeFromCategory(config.category);

  // Store-type specific categories & units
  const storeCategories = activeStoreDef.categories;
  const storeUnits = activeStoreDef.units;

  // Curated master items for this registered store
  const storeCatalogItems = activeStoreDef.sampleItems;

  // Initialize from storage; if not present, empty array (clean start for new users)
  const [items, setItems] = useState<InventoryItem[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY_INVENTORY);
      return saved ? JSON.parse(saved) : [];
    } catch {
      return [];
    }
  });

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('બધા (All)');
  const [showLowStockOnly, setShowLowStockOnly] = useState(false);

  // Bulk Edit Selection State
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());

  // Bulk Stock Update Modal State
  const [isBulkStockModalOpen, setIsBulkStockModalOpen] = useState(false);
  const [bulkUpdateMode, setBulkUpdateMode] = useState<'add' | 'set' | 'deduct'>('add');
  const [bulkStockValue, setBulkStockValue] = useState<number>(10);

  // In-Screen Banner Notification for Stock Updates
  const [stockBanner, setStockBanner] = useState<{
    type: 'warning' | 'success';
    title: string;
    message: string;
    timestamp: number;
  } | null>(null);

  // Modal State for Add / Edit Item
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingItem, setEditingItem] = useState<InventoryItem | null>(null);

  // Master Catalog Quick Picker Modal State (Dynamic across all 18 store types)
  const [isCatalogModalOpen, setIsCatalogModalOpen] = useState(false);
  const [catalogStoreTypeId, setCatalogStoreTypeId] = useState(activeStoreDef.id);
  const [catalogSearch, setCatalogSearch] = useState('');
  const [catalogCategory, setCatalogCategory] = useState('બધા (All)');
  const [selectedCatalogNames, setSelectedCatalogNames] = useState<Set<string>>(new Set());

  // Keep catalogStoreTypeId in sync when store registration changes
  useEffect(() => {
    setCatalogStoreTypeId(activeStoreDef.id);
  }, [activeStoreDef.id]);

  // Form Fields
  const [formData, setFormData] = useState<{
    name: string;
    category: string;
    sellingPrice: number;
    costPrice: number;
    stockQuantity: number;
    unit: string;
    lowStockThreshold: number;
    barcode: string;
  }>({
    name: '',
    category: storeCategories[1] || 'સામાન્ય',
    sellingPrice: 100,
    costPrice: 70,
    stockQuantity: 20,
    unit: storeUnits[0]?.value || 'નંગ / પીસ (Pcs)',
    lowStockThreshold: 5,
    barcode: '',
  });

  // Suggestion list in Add Product Modal
  const [nameSuggestions, setNameSuggestions] = useState<StoreProductTemplate[]>([]);
  const [showSuggestions, setShowSuggestions] = useState(false);

  // Save to localStorage whenever items change
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify(items));
    } catch {}
  }, [items]);

  // Sync real-time with Firestore collection 'inventory' (No forceful dummy seeding)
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
                category: data.category || storeCategories[1] || 'સામાન્ય',
                sellingPrice: Number(data.sellingPrice) || 0,
                costPrice: Number(data.costPrice) || 0,
                stockQuantity: Number(data.stockQuantity) || 0,
                unit: data.unit || storeUnits[0]?.value || 'નંગ / પીસ (Pcs)',
                lowStockThreshold: Number(data.lowStockThreshold) || 5,
                barcode: data.barcode || '',
                updatedAt: data.updatedAt || new Date().toISOString().slice(0, 10),
              });
            });
            setItems(list);
          }
        },
        (error) => {
          console.warn('Inventory stream note:', error);
        }
      );
      return () => unsubscribe();
    } catch (e) {
      console.warn('Firestore inventory error:', e);
    }
  }, [storeCategories, storeUnits]);

  // Trigger banner notification when saving stock updates
  const triggerStockNotification = (
    itemName: string,
    newQty: number,
    unit: string,
    isNew: boolean = false
  ) => {
    const isBelowFive = newQty < 5;
    const bannerType: 'warning' | 'success' = isBelowFive ? 'warning' : 'success';

    const title = isBelowFive
      ? '🚨 ઓછો સ્ટોક ચેતવણી (Low Stock Alert < 5)'
      : isNew
      ? '✅ નવી પ્રોડક્ટ ઉમેરાઈ (Product Saved)'
      : '✅ સ્ટોક અપડેટ સફળતાપૂર્વક સાચવ્યો (Stock Saved)';

    const message = isBelowFive
      ? `"${itemName}" નો સ્ટોક ૫ થી ઓછો છે (માત્ર ${newQty} ${unit} બાકી)! તાત્કાલિક રીસ્ટોક કરો.`
      : `"${itemName}" નો સ્ટોક સફળતાપૂર્વક સાચવ્યો: હાલમાં કુલ ${newQty} ${unit} ઉપલબ્ધ છે.`;

    const bannerObj = {
      type: bannerType,
      title,
      message,
      timestamp: Date.now(),
    };

    setStockBanner(bannerObj);
    onTriggerSoundboxBanner(`${title}: ${message}`);

    setTimeout(() => {
      setStockBanner((current) => (current?.timestamp === bannerObj.timestamp ? null : current));
    }, 6000);
  };

  const triggerBulkBanner = (
    type: 'warning' | 'success',
    title: string,
    message: string
  ) => {
    const bannerObj = {
      type,
      title,
      message,
      timestamp: Date.now(),
    };

    setStockBanner(bannerObj);
    onTriggerSoundboxBanner(`${title}: ${message}`);

    setTimeout(() => {
      setStockBanner((current) => (current?.timestamp === bannerObj.timestamp ? null : current));
    }, 6000);
  };

  // Quick stock quantity adjustments (+1 or -1)
  const handleAdjustStock = async (item: InventoryItem, delta: number) => {
    const newQty = Math.max(0, item.stockQuantity + delta);
    const updated = {
      ...item,
      stockQuantity: newQty,
      updatedAt: new Date().toISOString().slice(0, 10),
    };

    setItems((prev) => prev.map((i) => (i.id === item.id ? updated : i)));

    try {
      await updateDoc(doc(db, 'inventory', item.id), {
        stockQuantity: newQty,
        updatedAt: updated.updatedAt,
      });
    } catch {}

    triggerStockNotification(item.name, newQty, item.unit, false);
  };

  // Bulk Edit Selection Toggles
  const handleToggleSelect = (id: string) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  };

  const handleSelectAll = (filteredList: InventoryItem[]) => {
    if (selectedIds.size === filteredList.length && filteredList.length > 0) {
      setSelectedIds(new Set());
    } else {
      setSelectedIds(new Set(filteredList.map((i) => i.id)));
    }
  };

  const handleClearSelection = () => {
    setSelectedIds(new Set());
  };

  // Bulk Stock Update Action
  const handleApplyBulkStockUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (selectedIds.size === 0) return;

    const count = selectedIds.size;
    const today = new Date().toISOString().slice(0, 10);
    let itemsBelowFiveCreated = 0;

    const updatedList = items.map((item) => {
      if (!selectedIds.has(item.id)) return item;

      let newQty = item.stockQuantity;
      if (bulkUpdateMode === 'add') {
        newQty = Math.max(0, item.stockQuantity + bulkStockValue);
      } else if (bulkUpdateMode === 'deduct') {
        newQty = Math.max(0, item.stockQuantity - bulkStockValue);
      } else if (bulkUpdateMode === 'set') {
        newQty = Math.max(0, bulkStockValue);
      }

      if (newQty < 5) {
        itemsBelowFiveCreated++;
      }

      const updatedItem = {
        ...item,
        stockQuantity: newQty,
        updatedAt: today,
      };

      updateDoc(doc(db, 'inventory', item.id), {
        stockQuantity: newQty,
        updatedAt: today,
      }).catch(() => {});

      return updatedItem;
    });

    setItems(updatedList);
    setIsBulkStockModalOpen(false);
    setSelectedIds(new Set());

    const title =
      itemsBelowFiveCreated > 0
        ? `⚠️ બલ્ક સ્ટોક અપડેટ (${count} પ્રોડક્ટ્સ - ${itemsBelowFiveCreated} ઓછો સ્ટોક < ૫)`
        : `✅ બલ્ક સ્ટોક અપડેટ સફળ (${count} પ્રોડક્ટ્સ)`;

    const message =
      bulkUpdateMode === 'add'
        ? `પસંદ કરેલી ${count} પ્રોડક્ટ્સમાં +${bulkStockValue} સ્ટોક ઉમેરવામાં આવ્યો.`
        : bulkUpdateMode === 'deduct'
        ? `પસંદ કરેલી ${count} પ્રોડક્ટ્સમાંથી -${bulkStockValue} સ્ટોક બાદ કરવામાં આવ્યો.`
        : `પસંદ કરેલી ${count} પ્રોડક્ટ્સનો સ્ટોક સીધો ${bulkStockValue} સેટ કરવામાં આવ્યો.`;

    triggerBulkBanner(itemsBelowFiveCreated > 0 ? 'warning' : 'success', title, message);
  };

  // Bulk Delete Action
  const handleBulkDelete = async () => {
    if (selectedIds.size === 0) return;
    const count = selectedIds.size;

    if (
      !window.confirm(
        `શું તમે ખરેખર પસંદ કરેલી ${count} પ્રોડક્ટ્સ ઇન્વેન્ટરીમાંથી કાયમ માટે ડિલીટ કરવા માંગો છો?`
      )
    ) {
      return;
    }

    selectedIds.forEach((id) => {
      deleteDoc(doc(db, 'inventory', id)).catch(() => {});
    });

    setItems((prev) => prev.filter((i) => !selectedIds.has(i.id)));
    setSelectedIds(new Set());

    triggerBulkBanner(
      'warning',
      '🗑️ બલ્ક ડિલીટ સફળ (Bulk Delete)',
      `${count} પ્રોડક્ટ્સ ઇન્વેન્ટરીમાંથી સફળતાપૂર્વક ડિલીટ કરવામાં આવી.`
    );
  };

  // Clear Entire Inventory Function (For brand new login or fresh start)
  const handleClearEntireInventory = async () => {
    if (items.length === 0) return;
    const count = items.length;

    if (
      !window.confirm(
        `⚠️ ચેતવણી: શું તમે ખરેખર હાલની તમામ ${count} પ્રોડક્ટ્સ ડિલીટ કરીને નવી ક્લીયર ઇન્વેન્ટરી શરૂ કરવા માંગો છો?`
      )
    ) {
      return;
    }

    items.forEach((item) => {
      deleteDoc(doc(db, 'inventory', item.id)).catch(() => {});
    });

    setItems([]);
    setSelectedIds(new Set());
    localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify([]));

    triggerBulkBanner(
      'success',
      '✨ ઇન્વેન્ટરી સંપૂર્ણ સાફ થઈ (Clean Inventory)',
      'હવે તમારી ઇન્વેન્ટરી ક્લીયર છે. તમે તમારી પોતાની પ્રોડક્ટ્સ ઉમેરી શકો છો.'
    );
  };

  // Load Demo / Sample Items for the Active Store Type
  const handleLoadStoreSampleItems = async () => {
    const samples = activeStoreDef.sampleItems.map((tmpl, idx) => ({
      id: `item-${activeStoreDef.id}-${idx + 1}-${Date.now()}`,
      name: tmpl.name,
      category: tmpl.category,
      sellingPrice: tmpl.sellingPrice,
      costPrice: tmpl.costPrice,
      stockQuantity: tmpl.stockQuantity,
      unit: tmpl.unit,
      lowStockThreshold: tmpl.lowStockThreshold,
      barcode: tmpl.barcode || `MP-${Math.floor(1000000 + Math.random() * 9000000)}`,
      updatedAt: new Date().toISOString().slice(0, 10),
    }));

    samples.forEach((it) => {
      setDoc(doc(db, 'inventory', it.id), it).catch(() => {});
    });

    setItems(samples);
    triggerBulkBanner(
      'success',
      `📋 ${activeStoreDef.name} ના ડેમો સેમ્પલ્સ લોડ થયા`,
      `${samples.length} પ્રોડક્ટ્સ તમારી ઇન્વેન્ટરીમાં સફળતાપૂર્વક ઉમેરાઈ.`
    );
  };

  // Open modal for Adding
  const handleOpenAdd = () => {
    setEditingItem(null);
    setFormData({
      name: '',
      category: storeCategories[1] || 'સામાન્ય',
      sellingPrice: 100,
      costPrice: 70,
      stockQuantity: 20,
      unit: storeUnits[0]?.value || 'નંગ / પીસ (Pcs)',
      lowStockThreshold: 5,
      barcode: `MP-${Math.floor(1000000 + Math.random() * 9000000)}`,
    });
    setNameSuggestions([]);
    setShowSuggestions(false);
    setIsModalOpen(true);
  };

  // Open modal for Editing
  const handleOpenEdit = (item: InventoryItem) => {
    setEditingItem(item);
    setFormData({
      name: item.name,
      category: item.category,
      sellingPrice: item.sellingPrice,
      costPrice: item.costPrice,
      stockQuantity: item.stockQuantity,
      unit: item.unit,
      lowStockThreshold: item.lowStockThreshold,
      barcode: item.barcode || '',
    });
    setNameSuggestions([]);
    setShowSuggestions(false);
    setIsModalOpen(true);
  };

  // Auto-Suggest handler: searches across active store items + all store catalogs
  const handleNameChange = (val: string) => {
    setFormData({ ...formData, name: val });
    if (val.trim().length >= 1) {
      const q = val.toLowerCase().trim();

      // Search active store items first
      const activeMatches = storeCatalogItems.filter((tmpl) =>
        tmpl.name.toLowerCase().includes(q)
      );

      // Search all other store types if less than 6 matches
      const allOtherMatches: StoreProductTemplate[] = [];
      if (activeMatches.length < 6) {
        STORE_TYPES.forEach((st) => {
          if (st.id !== activeStoreDef.id) {
            st.sampleItems.forEach((tmpl) => {
              if (
                tmpl.name.toLowerCase().includes(q) &&
                !activeMatches.some((m) => m.name === tmpl.name)
              ) {
                allOtherMatches.push(tmpl);
              }
            });
          }
        });
      }

      const combined = [...activeMatches, ...allOtherMatches].slice(0, 6);
      setNameSuggestions(combined);
      setShowSuggestions(combined.length > 0);
    } else {
      setNameSuggestions([]);
      setShowSuggestions(false);
    }
  };

  // Select suggestion from master catalog
  const handleSelectSuggestion = (tmpl: StoreProductTemplate) => {
    setFormData({
      ...formData,
      name: tmpl.name,
      category: tmpl.category,
      sellingPrice: tmpl.sellingPrice,
      costPrice: tmpl.costPrice,
      unit: tmpl.unit,
      lowStockThreshold: tmpl.lowStockThreshold,
      barcode: tmpl.barcode || formData.barcode,
    });
    setShowSuggestions(false);
  };

  // Handle Save (Add or Update)
  const handleSaveItem = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!formData.name.trim() || formData.sellingPrice <= 0) {
      alert('કૃપા કરીને પ્રોડક્ટનું નામ અને માન્ય વેચાણ કિંમત દાખલ કરો.');
      return;
    }

    const today = new Date().toISOString().slice(0, 10);

    if (editingItem) {
      const updated: InventoryItem = {
        ...editingItem,
        ...formData,
        updatedAt: today,
      };
      setItems((prev) => prev.map((i) => (i.id === editingItem.id ? updated : i)));

      try {
        await setDoc(doc(db, 'inventory', editingItem.id), updated);
      } catch {}

      triggerStockNotification(updated.name, updated.stockQuantity, updated.unit, false);
    } else {
      const newId = `item-${Date.now()}`;
      const newItem: InventoryItem = {
        id: newId,
        ...formData,
        updatedAt: today,
      };
      setItems((prev) => [newItem, ...prev]);

      try {
        await setDoc(doc(db, 'inventory', newId), newItem);
      } catch {}

      triggerStockNotification(newItem.name, newItem.stockQuantity, newItem.unit, true);
    }

    setIsModalOpen(false);
  };

  // Delete item
  const handleDeleteItem = async (item: InventoryItem) => {
    if (!window.confirm(`શું તમે ખરેખર "${item.name}" ને ઇન્વેન્ટરીમાંથી ડિલીટ કરવા માંગો છો?`)) return;

    setItems((prev) => prev.filter((i) => i.id !== item.id));

    try {
      await deleteDoc(doc(db, 'inventory', item.id));
    } catch {}

    onTriggerSoundboxBanner(`"${item.name}" ઇન્વેન્ટરીમાંથી દૂર કરવામાં આવી.`);
  };

  // Selected Store Type in Master Catalog Modal
  const catalogActiveStore = STORE_TYPES.find((s) => s.id === catalogStoreTypeId) || activeStoreDef;

  // Filtered Master Catalog for Quick Picker Modal
  const filteredCatalog = catalogActiveStore.sampleItems.filter((item) => {
    const matchCat =
      catalogCategory === 'બધા (All)' || item.category === catalogCategory;
    const matchSearch =
      !catalogSearch ||
      item.name.toLowerCase().includes(catalogSearch.toLowerCase());
    return matchCat && matchSearch;
  });

  // Toggle selection in Master Catalog Modal
  const handleToggleCatalogItem = (name: string) => {
    setSelectedCatalogNames((prev) => {
      const next = new Set(prev);
      if (next.has(name)) {
        next.delete(name);
      } else {
        next.add(name);
      }
      return next;
    });
  };

  // Add all selected catalog items into inventory
  const handleAddSelectedCatalogItems = async () => {
    if (selectedCatalogNames.size === 0) return;
    const today = new Date().toISOString().slice(0, 10);
    const addedList: InventoryItem[] = [];

    const existingNames = new Set(items.map((i) => i.name.toLowerCase()));

    // Search across all store types for selected names
    STORE_TYPES.forEach((st) => {
      st.sampleItems.forEach((tmpl) => {
        if (selectedCatalogNames.has(tmpl.name)) {
          if (!existingNames.has(tmpl.name.toLowerCase())) {
            const newItem: InventoryItem = {
              id: `item-${Date.now()}-${Math.floor(Math.random() * 10000)}`,
              name: tmpl.name,
              category: tmpl.category,
              sellingPrice: tmpl.sellingPrice,
              costPrice: tmpl.costPrice,
              stockQuantity: tmpl.stockQuantity,
              unit: tmpl.unit,
              lowStockThreshold: tmpl.lowStockThreshold,
              barcode: tmpl.barcode || `MP-${Math.floor(1000000 + Math.random() * 9000000)}`,
              updatedAt: today,
            };
            addedList.push(newItem);
            existingNames.add(tmpl.name.toLowerCase());
            setDoc(doc(db, 'inventory', newItem.id), newItem).catch(() => {});
          }
        }
      });
    });

    if (addedList.length > 0) {
      setItems((prev) => [...addedList, ...prev]);
      triggerBulkBanner(
        'success',
        `✅ ${addedList.length} પ્રોડક્ટ્સ ઉમેરાઈ!`,
        `${catalogActiveStore.name} ના કેટલોગમાંથી પ્રોડક્ટ્સ સફળતાપૂર્વક ઇન્વેન્ટરીમાં સેવ થઈ.`
      );
    } else {
      alert('પસંદ કરેલી આઇટમ્સ પહેલેથી જ ઇન્વેન્ટરીમાં મોજૂદ છે.');
    }

    setSelectedCatalogNames(new Set());
    setIsCatalogModalOpen(false);
  };

  // Filtered Items (highlighting items with stockQuantity < 5)
  const filteredItems = items.filter((item) => {
    const matchesSearch =
      item.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
      item.category.toLowerCase().includes(searchQuery.toLowerCase()) ||
      (item.barcode && item.barcode.includes(searchQuery));

    const matchesCategory =
      selectedCategory === 'બધા (All)' || item.category === selectedCategory;

    const matchesLowStock = !showLowStockOnly || item.stockQuantity < 5;

    return matchesSearch && matchesCategory && matchesLowStock;
  });

  // Calculate Summary Metrics
  const totalStockCount = items.length;
  const totalStockUnits = items.reduce((acc, i) => acc + i.stockQuantity, 0);
  const totalInventoryValue = items.reduce((acc, i) => acc + i.stockQuantity * i.costPrice, 0);
  const totalPotentialRetail = items.reduce((acc, i) => acc + i.stockQuantity * i.sellingPrice, 0);
  const potentialProfit = totalPotentialRetail - totalInventoryValue;
  const itemsBelowFiveCount = items.filter((i) => i.stockQuantity < 5).length;

  // Export to CSV
  const handleExportCSV = () => {
    const headers = 'ID,Product Name,Category,Selling Price (INR),Cost Price (INR),Stock,Unit,Low Stock Alert (<5),Barcode\n';
    const rows = items
      .map(
        (i) =>
          `"${i.id}","${i.name}","${i.category}",${i.sellingPrice},${i.costPrice},${i.stockQuantity},"${i.unit}",${i.stockQuantity < 5 ? 'YES (<5)' : 'NO'},"${i.barcode || ''}"`
      )
      .join('\n');
    const blob = new Blob([headers + rows], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', `MyPay_${activeStoreDef.id}_Report_${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  const isAllFilteredSelected =
    filteredItems.length > 0 && filteredItems.every((i) => selectedIds.has(i.id));

  return (
    <div className="w-full max-w-md md:max-w-xl mx-auto pt-16 pb-28 px-3 md:px-4 space-y-3.5 select-none font-body-md relative">
      {/* Top Header Card with MyPay Logo, Store Type Badge, and Actions */}
      <div className="bg-surface-container-lowest rounded-2xl border border-outline-variant/70 p-3.5 shadow-xs flex items-center justify-between flex-wrap gap-2">
        <div className="flex items-center gap-2.5">
          <MyPayLogo size={40} />
          <div>
            <div className="flex items-center gap-1.5 flex-wrap">
              <h2 className="font-bold text-base text-primary font-headline-sm">ઇન્વેન્ટરી સ્ટોક મેનેજમેન્ટ</h2>
              <span className="text-[10px] bg-secondary-container text-secondary px-2 py-0.5 rounded-full font-bold flex items-center gap-1">
                <span className="material-symbols-outlined text-[13px]">{activeStoreDef.icon}</span>
                <span>{activeStoreDef.name.split(' (')[0]}</span>
              </span>
            </div>
            <p className="text-[11px] text-on-surface-variant font-label-sm">
              {config.shopName} • {totalStockCount} {t('total_products')}
            </p>
          </div>
        </div>

        {/* Action Buttons: Add Product + Master Catalog + Clear */}
        <div className="flex items-center gap-1.5">
          {items.length > 0 && (
            <button
              onClick={handleClearEntireInventory}
              type="button"
              className="p-1.5 text-error hover:bg-error-container/30 border border-error/20 rounded-xl text-xs active:scale-95 transition-all cursor-pointer"
              title="તમામ આઇટમ્સ સાફ કરી નવી ક્લીન ઇન્વેન્ટરી શરૂ કરો"
            >
              <span className="material-symbols-outlined text-[17px]">delete_sweep</span>
            </button>
          )}

          <button
            onClick={() => setIsCatalogModalOpen(true)}
            type="button"
            className="px-2.5 py-1.5 bg-primary/10 text-primary border border-primary/20 hover:bg-primary/20 font-bold rounded-xl text-xs flex items-center gap-1 active:scale-95 transition-all cursor-pointer"
            title={`${activeStoreDef.name} નો કેટલોગ જુઓ`}
          >
            <span className="material-symbols-outlined text-[15px]">dataset</span>
            <span>{t('master_catalog')}</span>
          </button>

          <button
            onClick={handleOpenAdd}
            type="button"
            className="px-3 py-1.5 bg-secondary text-white font-bold rounded-xl text-xs flex items-center gap-1 hover:bg-secondary/90 active:scale-95 transition-all shadow-xs cursor-pointer"
          >
            <span className="material-symbols-outlined text-[16px]">add</span>
            <span>{t('add_product')}</span>
          </button>
        </div>
      </div>

      {/* PROMINENT STOCK UPDATE BANNER NOTIFICATION */}
      {stockBanner && (
        <div
          className={`p-3.5 rounded-2xl border-2 flex items-start justify-between shadow-lg transition-all animate-in slide-in-from-top-3 duration-200 ${
            stockBanner.type === 'warning'
              ? 'bg-red-600 text-white border-red-700 shadow-red-200'
              : 'bg-emerald-700 text-white border-emerald-800 shadow-emerald-200'
          }`}
        >
          <div className="flex items-start gap-2.5">
            <span className="material-symbols-outlined text-[24px] material-symbols-fill shrink-0 mt-0.5">
              {stockBanner.type === 'warning' ? 'error' : 'check_circle'}
            </span>
            <div>
              <h4 className="font-bold text-xs font-headline-sm leading-tight">{stockBanner.title}</h4>
              <p className="text-[11px] opacity-95 mt-0.5 leading-snug">{stockBanner.message}</p>
            </div>
          </div>
          <button
            onClick={() => setStockBanner(null)}
            className="p-1 hover:bg-white/20 rounded-full text-white text-xs ml-2 shrink-0 cursor-pointer"
            title="બંધ કરો"
          >
            ✕
          </button>
        </div>
      )}

      {/* Stock Overview Bento Cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
        <div className="bg-surface-container-lowest p-2.5 rounded-xl border border-outline-variant shadow-2xs">
          <span className="text-[10px] text-on-surface-variant font-medium block">{t('total_products')}</span>
          <div className="flex items-baseline justify-between mt-1">
            <span className="text-xl font-bold text-primary font-headline-sm">{totalStockCount}</span>
            <span className="text-[10px] text-outline">{totalStockUnits} {storeUnits[0]?.value.split(' ')[0]}</span>
          </div>
        </div>

        <div className="bg-surface-container-lowest p-2.5 rounded-xl border border-outline-variant shadow-2xs">
          <span className="text-[10px] text-on-surface-variant font-medium block">{t('stock_value')}</span>
          <div className="flex items-baseline justify-between mt-1">
            <span className="text-base font-bold text-primary font-headline-sm">
              ₹{Math.round(totalInventoryValue).toLocaleString('en-IN')}
            </span>
          </div>
        </div>

        <div className="bg-surface-container-lowest p-2.5 rounded-xl border border-outline-variant shadow-2xs">
          <span className="text-[10px] text-on-surface-variant font-medium block">અંદાજિત માર્જિન</span>
          <div className="flex items-baseline justify-between mt-1">
            <span className="text-base font-bold text-secondary font-headline-sm">
              +₹{Math.round(potentialProfit).toLocaleString('en-IN')}
            </span>
          </div>
        </div>

        <div
          onClick={() => setShowLowStockOnly(!showLowStockOnly)}
          className={`p-2.5 rounded-xl border-2 cursor-pointer transition-all ${
            itemsBelowFiveCount > 0
              ? 'bg-red-50 border-red-500 text-red-900 shadow-xs'
              : 'bg-surface-container-lowest border-outline-variant text-on-surface'
          }`}
          title="૫ થી ઓછા સ્ટોક વાળી પ્રોડક્ટ્સ ફિલ્ટર કરવા ક્લિક કરો"
        >
          <div className="flex items-center justify-between">
            <span className="text-[10px] font-bold flex items-center gap-1 text-red-700">
              {itemsBelowFiveCount > 0 && (
                <span className="w-2 h-2 rounded-full bg-red-600 animate-ping"></span>
              )}
              {t('low_stock')}
            </span>
            <span className="material-symbols-outlined text-sm text-red-600 material-symbols-fill">warning</span>
          </div>
          <div className="flex items-baseline justify-between mt-1">
            <span className="text-xl font-bold font-headline-sm text-red-700">{itemsBelowFiveCount}</span>
            <span className="text-[9px] underline font-bold text-red-800">
              {showLowStockOnly ? 'બધા જુઓ' : 'લાલ હાઇલાઇટ'}
            </span>
          </div>
        </div>
      </div>

      {/* Search & Export Actions */}
      <div className="flex gap-2 items-center">
        <div className="relative flex-1">
          <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
            search
          </span>
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={`${activeStoreDef.name.split(' (')[0]} ની પ્રોડક્ટ અથવા બારકોડ શોધો...`}
            className="w-full bg-surface-container-lowest border border-outline-variant rounded-xl pl-9 pr-3 py-2 text-xs text-primary focus:border-secondary focus:outline-none"
          />
          {searchQuery && (
            <button
              onClick={() => setSearchQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-outline hover:text-primary text-xs"
            >
              ✕
            </button>
          )}
        </div>

        <button
          onClick={handleExportCSV}
          className="p-2 bg-surface-container hover:bg-surface-container-high border border-outline-variant rounded-xl text-primary flex items-center gap-1 text-xs font-semibold active:scale-95 cursor-pointer shadow-2xs"
          title="ઇન્વેન્ટરી એક્સેલ/CSV રિપોર્ટ ડાઉનલોડ કરો"
        >
          <span className="material-symbols-outlined text-[18px]">download</span>
          <span className="hidden sm:inline">CSV</span>
        </button>
      </div>

      {/* Dynamic Store-Specific Categories Filter Pills */}
      <div className="flex gap-1.5 overflow-x-auto no-scrollbar py-0.5">
        {storeCategories.map((cat) => (
          <button
            key={cat}
            onClick={() => setSelectedCategory(cat)}
            className={`px-2.5 py-1 rounded-full text-xs font-semibold whitespace-nowrap transition-all cursor-pointer ${
              selectedCategory === cat
                ? 'bg-primary text-white shadow-2xs font-bold'
                : 'bg-surface-container-low text-on-surface-variant hover:bg-surface-container border border-outline-variant/60'
            }`}
          >
            {cat}
          </button>
        ))}
      </div>

      {/* Active Low Stock Filter Banner */}
      {showLowStockOnly && (
        <div className="p-2.5 bg-red-100 border-2 border-red-400 rounded-xl flex items-center justify-between text-xs text-red-900">
          <span className="flex items-center gap-1.5 font-bold">
            <span className="material-symbols-outlined text-base text-red-700 material-symbols-fill">warning</span>
            ફક્ત લાલ હાઇલાઇટ વાળી પ્રોડક્ટ્સ (જથ્થો ૫ થી ઓછો: {filteredItems.length})
          </span>
          <button
            onClick={() => setShowLowStockOnly(false)}
            className="text-[11px] underline font-bold text-red-900 hover:text-red-950"
          >
            બધી પ્રોડક્ટ્સ બતાવો
          </button>
        </div>
      )}

      {/* BULK SELECTION CONTROL BAR */}
      {items.length > 0 && (
        <div className="bg-surface-container-lowest p-2 rounded-xl border border-outline-variant/70 flex items-center justify-between text-xs">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => handleSelectAll(filteredItems)}
              className={`px-2.5 py-1 rounded-lg border font-bold flex items-center gap-1.5 transition-all text-xs cursor-pointer ${
                isAllFilteredSelected
                  ? 'bg-primary text-white border-primary'
                  : 'bg-surface-container hover:bg-surface-container-high border-outline-variant text-primary'
              }`}
            >
              <span className="material-symbols-outlined text-[16px]">
                {isAllFilteredSelected ? 'check_box' : selectedIds.size > 0 ? 'indeterminate_check_box' : 'check_box_outline_blank'}
              </span>
              <span>{isAllFilteredSelected ? 'બધા અનસિલેક્ટ' : t('select_all')}</span>
            </button>

            {selectedIds.size > 0 && (
              <span className="text-[11px] font-bold text-primary bg-primary/10 px-2 py-0.5 rounded-full">
                {selectedIds.size} પસંદ કરેલ
              </span>
            )}
          </div>

          {selectedIds.size > 0 ? (
            <div className="flex items-center gap-1.5">
              <button
                onClick={() => setIsBulkStockModalOpen(true)}
                className="px-2.5 py-1 bg-secondary text-white font-bold rounded-lg hover:bg-secondary/90 active:scale-95 flex items-center gap-1 cursor-pointer shadow-2xs text-[11px]"
                title="પસંદ કરેલી આઇટમ્સનો સ્ટોક બલ્કમાં અપડેટ કરો"
              >
                <span className="material-symbols-outlined text-[15px]">edit_calendar</span>
                <span>{t('bulk_stock')}</span>
              </button>

              <button
                onClick={handleBulkDelete}
                className="px-2 py-1 bg-red-600 text-white font-bold rounded-lg hover:bg-red-700 active:scale-95 flex items-center gap-1 cursor-pointer shadow-2xs text-[11px]"
                title="પસંદ કરેલી તમામ આઇટમ્સ ડિલીટ કરો"
              >
                <span className="material-symbols-outlined text-[15px]">delete</span>
                <span>{t('delete')} ({selectedIds.size})</span>
              </button>

              <button
                onClick={handleClearSelection}
                className="p-1 hover:bg-surface-container rounded-lg text-outline text-xs"
                title="સિલેક્શન રદ કરો"
              >
                ✕
              </button>
            </div>
          ) : (
            <span className="text-[11px] text-outline">બલ્ક સ્ટોક/ડિલીટ માટે ટીક કરો</span>
          )}
        </div>
      )}

      {/* Inventory Item List OR Clean Welcome State for Registered Store Type */}
      <div className="space-y-2.5">
        {items.length > 0 && (
          <div className="flex items-center justify-between px-1 text-xs text-on-surface-variant">
            <span>પ્રોડક્ટ્સ ({filteredItems.length})</span>
            <span className="text-[11px] text-outline">લાલ રંગ = જથ્થો ૫ થી ઓછો</span>
          </div>
        )}

        {items.length === 0 ? (
          /* CLEAN INVENTORY EMPTY STATE CUSTOMIZED FOR REGISTERED STORE TYPE */
          <div className="p-6 md:p-8 bg-surface-container-lowest rounded-3xl border-2 border-dashed border-outline-variant text-center space-y-4 shadow-sm animate-in fade-in">
            <div className="w-16 h-16 rounded-2xl bg-secondary-container/60 text-secondary flex items-center justify-center mx-auto shadow-inner">
              <span className="material-symbols-outlined text-4xl">{activeStoreDef.icon}</span>
            </div>
            <div className="space-y-1">
              <h3 className="font-bold text-base text-primary font-headline-sm">
                🎉 {activeStoreDef.name.split(' (')[0]} ઇન્વેન્ટરી તૈયાર છે!
              </h3>
              <p className="text-xs text-on-surface-variant max-w-sm mx-auto leading-relaxed">
                {activeStoreDef.description}. તમે તમારી પોતાની પ્રોડક્ટ્સ ઉમેરી શકો છો અથવા તૈયાર કેટલોગમાંથી ૧-ક્લિકમાં પસંદ કરી શકો છો.
              </p>
            </div>

            <div className="flex flex-col sm:flex-row items-center justify-center gap-2 pt-2">
              <button
                onClick={handleOpenAdd}
                className="w-full sm:w-auto px-4 py-2.5 bg-secondary text-white text-xs font-bold rounded-xl active:scale-95 shadow-xs hover:bg-secondary/90 flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <span className="material-symbols-outlined text-[17px]">add_circle</span>
                <span>{t('add_product')}</span>
              </button>

              <button
                onClick={() => setIsCatalogModalOpen(true)}
                className="w-full sm:w-auto px-4 py-2.5 bg-primary text-white text-xs font-bold rounded-xl active:scale-95 shadow-xs hover:bg-primary/90 flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <span className="material-symbols-outlined text-[17px]">dataset</span>
                <span>📦 {activeStoreDef.name.split(' (')[0]} કેટલોગમાંથી ઉમેરો</span>
              </button>
            </div>

            <div className="pt-2 border-t border-outline-variant/40">
              <button
                onClick={handleLoadStoreSampleItems}
                className="text-[11px] text-outline hover:text-primary font-semibold underline cursor-pointer"
              >
                ટેસ્ટિંગ માટે આ સ્ટોરની ડેમો આઇટમ્સ લોડ કરો
              </button>
            </div>
          </div>
        ) : filteredItems.length === 0 ? (
          <div className="p-8 bg-surface-container-lowest rounded-2xl border border-outline-variant text-center space-y-2">
            <span className="material-symbols-outlined text-4xl text-outline">search_off</span>
            <p className="font-bold text-xs text-primary">કોઈ પ્રોડક્ટ મળી નથી</p>
            <p className="text-[11px] text-outline">બીજો શબ્દ શોધો અથવા નવી પ્રોડક્ટ ઉમેરો.</p>
            <button
              onClick={handleOpenAdd}
              className="mt-2 px-3 py-1.5 bg-secondary text-white text-xs font-bold rounded-xl"
            >
              {t('add_product')}
            </button>
          </div>
        ) : (
          filteredItems.map((item) => {
            const isBelowFive = item.stockQuantity < 5;
            const isOutOfStock = item.stockQuantity === 0;
            const isSelected = selectedIds.has(item.id);

            return (
              <div
                key={item.id}
                className={`p-3.5 rounded-2xl border-2 transition-all shadow-xs relative ${
                  isSelected
                    ? 'ring-2 ring-primary border-primary bg-primary/5'
                    : isBelowFive
                    ? 'border-red-500 bg-red-50/95 shadow-red-100 ring-2 ring-red-400/40'
                    : item.stockQuantity <= item.lowStockThreshold
                    ? 'border-amber-300 bg-amber-50/50'
                    : 'border-outline-variant/70 bg-surface-container-lowest'
                }`}
              >
                <div className="flex items-start justify-between gap-2.5">
                  {/* Left: Bulk Checkbox Selector */}
                  <div className="pt-0.5 shrink-0">
                    <button
                      type="button"
                      onClick={() => handleToggleSelect(item.id)}
                      className={`w-6 h-6 rounded-lg border-2 flex items-center justify-center transition-all cursor-pointer ${
                        isSelected
                          ? 'bg-primary border-primary text-white shadow-2xs'
                          : isBelowFive
                          ? 'border-red-400 bg-white hover:bg-red-50 text-transparent'
                          : 'border-outline-variant bg-white hover:bg-surface-container text-transparent'
                      }`}
                      title={isSelected ? 'પસંદગી રદ કરો' : 'બલ્ક એડિટ માટે સિલેક્ટ કરો'}
                    >
                      <span className="material-symbols-outlined text-[16px] font-bold">check</span>
                    </button>
                  </div>

                  {/* Middle Column: Product Info */}
                  <div className="space-y-1.5 flex-1">
                    <div className="flex items-center gap-1.5 flex-wrap">
                      <h4
                        className={`font-bold text-xs font-headline-sm ${
                          isBelowFive ? 'text-red-950 font-extrabold' : 'text-primary'
                        }`}
                      >
                        {item.name}
                      </h4>
                      <span
                        className={`text-[9px] px-1.5 py-0.2 rounded-full border font-medium ${
                          isBelowFive
                            ? 'bg-red-100 text-red-800 border-red-200'
                            : 'bg-surface-container text-on-surface-variant border-outline-variant/50'
                        }`}
                      >
                        {item.category}
                      </span>
                    </div>

                    {/* RED HIGHLIGHT BADGE FOR LOW STOCK BELOW 5 */}
                    {isBelowFive && (
                      <div className="inline-flex items-center gap-1 bg-red-600 text-white font-extrabold text-[10px] px-2 py-0.5 rounded-full shadow-2xs">
                        <span className="material-symbols-outlined text-[13px] material-symbols-fill">warning</span>
                        <span>{isOutOfStock ? 'સ્ટોક ખલાસ (0) - તાત્કાલિક ભરો' : `ઓછો સ્ટોક (${item.stockQuantity} < ૫) - રીસ્ટોક કરો`}</span>
                      </div>
                    )}

                    <div className="flex items-center gap-3 text-xs">
                      <div>
                        <span className="text-[10px] text-on-surface-variant">વેચાણ: </span>
                        <strong className={isBelowFive ? 'text-red-900 font-bold' : 'text-primary font-bold'}>
                          ₹{item.sellingPrice}
                        </strong>
                        <span className="text-[10px] text-outline">/{item.unit}</span>
                      </div>

                      <div className="text-[11px] text-outline">
                        ખરીદ: ₹{item.costPrice} (નફો: +₹{(item.sellingPrice - item.costPrice).toFixed(1)})
                      </div>
                    </div>

                    {item.barcode && (
                      <span className="text-[9px] font-mono text-outline block">SKU: {item.barcode}</span>
                    )}
                  </div>

                  {/* Right Column: Tactile Stock Controller */}
                  <div className="flex flex-col items-end gap-1.5 shrink-0">
                    <div
                      className={`flex items-center gap-1 p-1 rounded-xl border ${
                        isBelowFive
                          ? 'bg-red-100/80 border-red-300'
                          : 'bg-surface-container-low border-outline-variant/60'
                      }`}
                    >
                      <button
                        onClick={() => handleAdjustStock(item, -1)}
                        className={`w-7 h-7 rounded-lg border flex items-center justify-center font-bold active:scale-90 text-sm cursor-pointer shadow-2xs ${
                          isBelowFive
                            ? 'bg-white text-red-700 border-red-300 hover:bg-red-50'
                            : 'bg-surface-container-lowest text-primary border-outline-variant/50 hover:bg-surface-container'
                        }`}
                        title="૧ સ્ટોક બાદ કરો (-1)"
                      >
                        -
                      </button>

                      <div className="min-w-10 text-center px-1">
                        <span
                          className={`font-mono text-base font-extrabold block leading-tight ${
                            isBelowFive ? 'text-red-600' : 'text-primary'
                          }`}
                        >
                          {item.stockQuantity}
                        </span>
                        <span
                          className={`text-[8px] block leading-none font-semibold ${
                            isBelowFive ? 'text-red-800' : 'text-outline'
                          }`}
                        >
                          {item.unit.split(' ')[0]}
                        </span>
                      </div>

                      <button
                        onClick={() => handleAdjustStock(item, 1)}
                        className={`w-7 h-7 rounded-lg font-bold active:scale-90 text-sm cursor-pointer shadow-2xs text-white ${
                          isBelowFive
                            ? 'bg-red-600 hover:bg-red-700'
                            : 'bg-secondary hover:bg-secondary/90'
                        }`}
                        title="૧ સ્ટોક ઉમેરો (+1)"
                      >
                        +
                      </button>
                    </div>

                    {isBelowFive && (
                      <span className="text-[9px] bg-red-100 text-red-700 border border-red-300 px-1.5 py-0.2 rounded font-extrabold flex items-center gap-0.5">
                        <span className="w-1.5 h-1.5 rounded-full bg-red-600 animate-ping"></span>
                        જથ્થો &lt; ૫
                      </span>
                    )}
                  </div>
                </div>

                {/* Bottom Row Actions for this item */}
                <div
                  className={`flex items-center justify-between pt-2 mt-2 border-t text-[11px] ${
                    isBelowFive ? 'border-red-200' : 'border-outline-variant/40'
                  }`}
                >
                  <span className={`text-[10px] ${isBelowFive ? 'text-red-800 font-medium' : 'text-outline'}`}>
                    છેલ્લું અપડેટ: {item.updatedAt || 'આજે'}
                  </span>

                  <div className="flex items-center gap-1.5">
                    {onSellInPOS && (
                      <button
                        onClick={() => onSellInPOS(item)}
                        className={`px-2 py-0.5 rounded font-bold flex items-center gap-0.5 cursor-pointer text-[10px] ${
                          isBelowFive
                            ? 'bg-red-100 text-red-800 hover:bg-red-200'
                            : 'bg-primary/10 text-primary hover:bg-primary/20'
                        }`}
                        title="આ પ્રોડક્ટ સીધા POS કાઉન્ટરમાં વેચો"
                      >
                        <span className="material-symbols-outlined text-[13px]">point_of_sale</span>
                        <span>POS માં ઉમેરો</span>
                      </button>
                    )}

                    <button
                      onClick={() => handleOpenEdit(item)}
                      className={`px-1.5 py-0.5 rounded font-semibold text-[10px] cursor-pointer ${
                        isBelowFive
                          ? 'text-red-800 hover:bg-red-100'
                          : 'text-secondary hover:bg-secondary/10'
                      }`}
                    >
                      {t('edit')}
                    </button>

                    <button
                      onClick={() => handleDeleteItem(item)}
                      className="px-1.5 py-0.5 text-error hover:bg-error-container/40 rounded font-semibold text-[10px] cursor-pointer"
                    >
                      {t('delete')}
                    </button>
                  </div>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* FLOATING BULK ACTIONS DOCK (Visible whenever items are selected) */}
      {selectedIds.size > 0 && (
        <div className="fixed bottom-14 left-0 right-0 z-40 max-w-md md:max-w-xl mx-auto px-3 animate-in slide-in-from-bottom-5">
          <div className="bg-primary text-white p-3 rounded-2xl shadow-2xl border-2 border-white/20 flex items-center justify-between gap-2 backdrop-blur-md">
            <div className="flex items-center gap-2">
              <span className="w-6 h-6 rounded-full bg-secondary text-white font-bold text-xs flex items-center justify-center">
                {selectedIds.size}
              </span>
              <span className="font-bold text-xs hidden sm:inline">આઇટમ્સ સિલેક્ટ કરેલ</span>
            </div>

            <div className="flex items-center gap-2">
              <button
                onClick={() => setIsBulkStockModalOpen(true)}
                className="px-3 py-1.5 bg-secondary text-white font-bold rounded-xl text-xs flex items-center gap-1 hover:bg-secondary/90 active:scale-95 transition-all shadow-xs cursor-pointer"
              >
                <span className="material-symbols-outlined text-[16px]">edit_note</span>
                <span>{t('bulk_stock')}</span>
              </button>

              <button
                onClick={handleBulkDelete}
                className="px-3 py-1.5 bg-red-600 text-white font-bold rounded-xl text-xs flex items-center gap-1 hover:bg-red-700 active:scale-95 transition-all shadow-xs cursor-pointer"
              >
                <span className="material-symbols-outlined text-[16px]">delete_forever</span>
                <span>{t('delete')} ({selectedIds.size})</span>
              </button>

              <button
                onClick={handleClearSelection}
                className="p-1.5 bg-white/10 hover:bg-white/20 rounded-xl text-white text-xs cursor-pointer"
                title="સિલેક્શન રદ કરો"
              >
                ✕
              </button>
            </div>
          </div>
        </div>
      )}

      {/* MASTER CATALOG QUICK PICKER MODAL (With All 18 Store Types Selector!) */}
      {isCatalogModalOpen && (
        <div className="fixed inset-0 z-50 bg-primary/80 backdrop-blur-xs flex items-center justify-center p-3 md:p-4">
          <div className="w-full max-w-xl bg-surface-container-lowest rounded-3xl shadow-2xl border-2 border-primary overflow-hidden flex flex-col max-h-[88vh] animate-in zoom-in-95">
            {/* Modal Header */}
            <div className="bg-primary-container text-on-primary px-4 py-3 flex items-center justify-between shrink-0">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-secondary-fixed">dataset</span>
                <div>
                  <h3 className="font-bold text-sm text-surface-container-lowest">
                    માસ્ટર કેટલોગ (Master Product Catalog)
                  </h3>
                  <p className="text-[10px] text-on-primary-container">
                    તમારી દુકાન મુજબ તૈયાર પ્રોડક્ટ્સ પસંદ કરી ૧-ક્લિકમાં ઇન્વેન્ટરીમાં ઉમેરો
                  </p>
                </div>
              </div>
              <button
                onClick={() => setIsCatalogModalOpen(false)}
                className="w-7 h-7 rounded-full bg-white/10 flex items-center justify-center text-white hover:bg-white/20 cursor-pointer"
              >
                ✕
              </button>
            </div>

            {/* Store Type Switcher Bar inside Catalog */}
            <div className="p-2.5 bg-surface-container border-b border-outline-variant/60 shrink-0">
              <div className="flex items-center justify-between mb-1.5">
                <span className="text-[11px] font-bold text-primary flex items-center gap-1">
                  <span className="material-symbols-outlined text-[15px] text-secondary">storefront</span>
                  <span>સ્ટોર કેટેગરી પસંદ કરો (૧૮ સ્ટોર પ્રકાર):</span>
                </span>
                <span className="text-[10px] text-outline font-semibold">
                  હાલની પસંદગી: {catalogActiveStore.name.split(' (')[0]}
                </span>
              </div>
              <div className="flex gap-1.5 overflow-x-auto no-scrollbar py-0.5">
                {STORE_TYPES.map((st) => (
                  <button
                    key={st.id}
                    onClick={() => {
                      setCatalogStoreTypeId(st.id);
                      setCatalogCategory('બધા (All)');
                    }}
                    className={`px-2.5 py-1 rounded-xl text-[11px] font-bold whitespace-nowrap transition-all flex items-center gap-1 cursor-pointer ${
                      catalogStoreTypeId === st.id
                        ? 'bg-secondary text-white shadow-2xs'
                        : 'bg-surface-container-lowest text-on-surface-variant hover:bg-surface-container-high border border-outline-variant/60'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[13px]">{st.icon}</span>
                    <span>{st.name.split(' (')[0]}</span>
                  </button>
                ))}
              </div>
            </div>

            {/* Search & Filter Toolbar */}
            <div className="p-3 border-b border-outline-variant/60 space-y-2 shrink-0 bg-surface-container-low">
              <div className="relative">
                <span className="material-symbols-outlined absolute left-3 top-1/2 -translate-y-1/2 text-outline text-[18px]">
                  search
                </span>
                <input
                  type="text"
                  value={catalogSearch}
                  onChange={(e) => setCatalogSearch(e.target.value)}
                  placeholder={`${catalogActiveStore.name.split(' (')[0]} ની પ્રોડક્ટ શોધો...`}
                  className="w-full pl-9 pr-3 py-2 text-xs bg-surface-container-lowest border border-outline-variant rounded-xl focus:border-secondary focus:outline-none"
                />
              </div>

              {/* Category Pills for this store */}
              <div className="flex gap-1.5 overflow-x-auto no-scrollbar py-0.5">
                {catalogActiveStore.categories.map((cat) => (
                  <button
                    key={cat}
                    onClick={() => setCatalogCategory(cat)}
                    className={`px-2 py-0.5 rounded-full text-[11px] font-semibold whitespace-nowrap transition-all cursor-pointer ${
                      catalogCategory === cat
                        ? 'bg-primary text-white shadow-2xs font-bold'
                        : 'bg-surface-container text-on-surface-variant hover:bg-surface-container-high'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            {/* Catalog Items List */}
            <div className="p-3 overflow-y-auto flex-1 space-y-2 text-xs">
              <div className="flex items-center justify-between text-[11px] text-on-surface-variant px-1">
                <span>ઉપલબ્ધ આઇટમ્સ ({filteredCatalog.length})</span>
                <button
                  type="button"
                  onClick={() => {
                    if (selectedCatalogNames.size === filteredCatalog.length) {
                      setSelectedCatalogNames(new Set());
                    } else {
                      setSelectedCatalogNames(new Set(filteredCatalog.map((i) => i.name)));
                    }
                  }}
                  className="text-secondary font-bold underline cursor-pointer"
                >
                  {selectedCatalogNames.size === filteredCatalog.length
                    ? 'બધા અનસિલેક્ટ'
                    : 'આ કેટેગરીની બધી પસંદ કરો'}
                </button>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {filteredCatalog.map((tmpl) => {
                  const isChecked = selectedCatalogNames.has(tmpl.name);
                  const isAlreadyInInventory = items.some(
                    (i) => i.name.toLowerCase() === tmpl.name.toLowerCase()
                  );

                  return (
                    <div
                      key={tmpl.name}
                      onClick={() => !isAlreadyInInventory && handleToggleCatalogItem(tmpl.name)}
                      className={`p-2.5 rounded-xl border flex items-start gap-2.5 transition-all ${
                        isAlreadyInInventory
                          ? 'opacity-60 bg-surface-container-low border-outline-variant/50 cursor-not-allowed'
                          : isChecked
                          ? 'border-primary bg-primary/5 ring-1 ring-primary cursor-pointer'
                          : 'border-outline-variant bg-surface-container-lowest hover:border-secondary cursor-pointer'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={isChecked || isAlreadyInInventory}
                        disabled={isAlreadyInInventory}
                        onChange={() => {}}
                        className="mt-1 accent-primary rounded cursor-pointer"
                      />

                      <div className="flex-1 space-y-0.5">
                        <div className="flex items-center justify-between gap-1">
                          <h5 className="font-bold text-xs text-primary leading-tight line-clamp-1">
                            {tmpl.name}
                          </h5>
                          {isAlreadyInInventory && (
                            <span className="text-[9px] bg-secondary-container text-secondary px-1 py-0.2 rounded font-bold shrink-0">
                              ઉમેરેલ છે
                            </span>
                          )}
                        </div>

                        <span className="text-[9px] text-outline block">{tmpl.category}</span>

                        <div className="flex items-center justify-between text-[11px] pt-1">
                          <span className="font-bold text-primary">₹{tmpl.sellingPrice}</span>
                          <span className="text-[10px] text-on-surface-variant font-medium">
                            {tmpl.stockQuantity} {tmpl.unit}
                          </span>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Modal Footer Actions */}
            <div className="p-3 bg-surface-container-low border-t border-outline-variant/60 flex items-center justify-between gap-2 shrink-0">
              <span className="text-xs font-bold text-primary">
                {selectedCatalogNames.size} આઇટમ્સ પસંદ કરેલ
              </span>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setIsCatalogModalOpen(false)}
                  className="px-3 py-2 bg-surface-container text-on-surface-variant font-bold rounded-xl text-xs cursor-pointer"
                >
                  {t('cancel')}
                </button>

                <button
                  type="button"
                  onClick={handleAddSelectedCatalogItems}
                  disabled={selectedCatalogNames.size === 0}
                  className="px-4 py-2 bg-secondary disabled:opacity-50 text-white font-bold rounded-xl text-xs active:scale-95 transition-all shadow-xs cursor-pointer flex items-center gap-1"
                >
                  <span className="material-symbols-outlined text-[16px]">add_box</span>
                  <span>પસંદ કરેલી આઇટમ્સ ઉમેરો ({selectedCatalogNames.size})</span>
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* BULK STOCK UPDATE MODAL */}
      {isBulkStockModalOpen && (
        <div className="fixed inset-0 z-50 bg-primary/80 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-md bg-surface-container-lowest rounded-2xl shadow-2xl border-2 border-primary overflow-hidden animate-in zoom-in-95">
            <div className="bg-primary-container text-on-primary px-4 py-3 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-secondary-fixed">inventory_2</span>
                <div>
                  <h3 className="font-bold text-sm text-surface-container-lowest">
                    બલ્ક સ્ટોક અપડેટ ({selectedIds.size} પ્રોડક્ટ્સ)
                  </h3>
                  <p className="text-[10px] text-on-primary-container">
                    પસંદ કરેલી તમામ આઇટમ્સનો સ્ટોક એકસાથે બદલો
                  </p>
                </div>
              </div>
              <button
                onClick={() => setIsBulkStockModalOpen(false)}
                className="w-7 h-7 rounded-full bg-white/10 flex items-center justify-center text-white hover:bg-white/20 cursor-pointer"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleApplyBulkStockUpdate} className="p-4 space-y-3.5 text-xs">
              <div className="space-y-1.5">
                <label className="font-bold text-primary block">અપડેટ પદ્ધતિ પસંદ કરો (Update Method):</label>
                <div className="grid grid-cols-3 gap-2">
                  <button
                    type="button"
                    onClick={() => setBulkUpdateMode('add')}
                    className={`p-2 rounded-xl border text-center font-bold transition-all cursor-pointer ${
                      bulkUpdateMode === 'add'
                        ? 'border-secondary bg-secondary-container/40 text-secondary ring-1 ring-secondary'
                        : 'border-outline-variant bg-surface-container-low text-on-surface-variant'
                    }`}
                  >
                    + ઉમેરો (Add)
                  </button>
                  <button
                    type="button"
                    onClick={() => setBulkUpdateMode('deduct')}
                    className={`p-2 rounded-xl border text-center font-bold transition-all cursor-pointer ${
                      bulkUpdateMode === 'deduct'
                        ? 'border-secondary bg-secondary-container/40 text-secondary ring-1 ring-secondary'
                        : 'border-outline-variant bg-surface-container-low text-on-surface-variant'
                    }`}
                  >
                    - બાદ કરો (Deduct)
                  </button>
                  <button
                    type="button"
                    onClick={() => setBulkUpdateMode('set')}
                    className={`p-2 rounded-xl border text-center font-bold transition-all cursor-pointer ${
                      bulkUpdateMode === 'set'
                        ? 'border-secondary bg-secondary-container/40 text-secondary ring-1 ring-secondary'
                        : 'border-outline-variant bg-surface-container-low text-on-surface-variant'
                    }`}
                  >
                    = સેટ કરો (Set)
                  </button>
                </div>
              </div>

              <div className="space-y-1">
                <label className="font-bold text-primary block">
                  {bulkUpdateMode === 'add'
                    ? 'દરેક પ્રોડક્ટમાં કેટલો સ્ટોક ઉમેરવો છે?'
                    : bulkUpdateMode === 'deduct'
                    ? 'દરેક પ્રોડક્ટમાંથી કેટલો સ્ટોક બાદ કરવો છે?'
                    : 'તમામ પ્રોડક્ટ્સનો સ્ટોક કેટલો સેટ કરવો છે?'}
                </label>
                <div className="flex items-center gap-2">
                  <input
                    type="number"
                    min="0"
                    value={bulkStockValue}
                    onChange={(e) => setBulkStockValue(Math.max(0, parseInt(e.target.value, 10) || 0))}
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-base font-bold text-primary font-mono focus:border-secondary focus:outline-none"
                    required
                  />
                  <span className="text-xs font-semibold text-on-surface-variant shrink-0">યુનિટ્સ</span>
                </div>
              </div>

              <div className="pt-2 flex gap-2">
                <button
                  type="submit"
                  className="flex-1 py-2.5 bg-secondary text-white font-bold rounded-xl active:scale-95 shadow-xs text-xs cursor-pointer hover:bg-secondary/90 flex items-center justify-center gap-1"
                >
                  <span className="material-symbols-outlined text-base">check</span>
                  <span>બલ્ક સ્ટોક સાચવો ({selectedIds.size} Items)</span>
                </button>
                <button
                  type="button"
                  onClick={() => setIsBulkStockModalOpen(false)}
                  className="px-4 py-2.5 bg-surface-container text-on-surface-variant font-bold rounded-xl active:scale-95 text-xs cursor-pointer"
                >
                  {t('cancel')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Add / Edit Product Modal tailored for active store type */}
      {isModalOpen && (
        <div className="fixed inset-0 z-50 bg-primary/80 backdrop-blur-xs flex items-center justify-center p-3 md:p-4">
          <div className="w-full max-w-md bg-surface-container-lowest rounded-2xl shadow-2xl border-2 border-primary overflow-hidden animate-in zoom-in-95">
            <div className="bg-primary-container text-on-primary px-4 py-3 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <span className="material-symbols-outlined text-secondary-fixed">
                  {editingItem ? 'edit_note' : 'add_box'}
                </span>
                <div>
                  <h3 className="font-bold text-sm text-surface-container-lowest">
                    {editingItem ? 'પ્રોડક્ટ વિગતો એડિટ કરો' : 'નવી પ્રોડક્ટ ઇન્વેન્ટરીમાં ઉમેરો'}
                  </h3>
                  <p className="text-[10px] text-on-primary-container">
                    સ્ટોર પ્રકાર: {activeStoreDef.name.split(' (')[0]}
                  </p>
                </div>
              </div>
              <button
                onClick={() => setIsModalOpen(false)}
                className="w-7 h-7 rounded-full bg-white/10 flex items-center justify-center text-white hover:bg-white/20 cursor-pointer"
              >
                ✕
              </button>
            </div>

            <form onSubmit={handleSaveItem} className="p-4 space-y-3 text-xs max-h-[82vh] overflow-y-auto">
              {/* Product Name with Instant Suggestions for this store type */}
              <div className="relative">
                <div className="flex items-center justify-between mb-1">
                  <label className="font-bold text-primary block">
                    પ્રોડક્ટનું નામ (Product Name) *
                  </label>
                  <span className="text-[10px] text-secondary font-semibold">
                    💡 ઓટો-સુઝેશન સક્રિય છે
                  </span>
                </div>
                <input
                  type="text"
                  value={formData.name}
                  onChange={(e) => handleNameChange(e.target.value)}
                  placeholder={`દા.ત. ${activeStoreDef.sampleItems[0]?.name || 'પ્રોડક્ટ નામ'}`}
                  className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs text-primary focus:border-secondary focus:outline-none"
                  required
                />

                {/* Suggestions Dropdown */}
                {showSuggestions && nameSuggestions.length > 0 && (
                  <div className="absolute left-0 right-0 top-full mt-1 bg-surface-container-lowest border-2 border-secondary rounded-xl shadow-xl z-30 max-h-48 overflow-y-auto">
                    <div className="p-1.5 bg-secondary/10 text-[10px] font-bold text-secondary flex items-center justify-between">
                      <span>તૈયાર કેટલોગમાંથી ઝડપી પસંદ કરો:</span>
                      <button
                        type="button"
                        onClick={() => setShowSuggestions(false)}
                        className="text-outline hover:text-primary"
                      >
                        ✕
                      </button>
                    </div>
                    {nameSuggestions.map((tmpl) => (
                      <div
                        key={tmpl.name}
                        onClick={() => handleSelectSuggestion(tmpl)}
                        className="p-2 hover:bg-secondary-container/40 cursor-pointer border-b border-outline-variant/40 flex items-center justify-between gap-1 text-xs"
                      >
                        <div>
                          <strong className="text-primary block text-[11px]">{tmpl.name}</strong>
                          <span className="text-[9px] text-on-surface-variant">
                            {tmpl.category} • MRP ₹{tmpl.sellingPrice}
                          </span>
                        </div>
                        <span className="text-[10px] bg-secondary-container text-secondary font-bold px-1.5 py-0.5 rounded">
                          {tmpl.unit}
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Store-Specific Category Dropdown */}
              <div>
                <label className="font-bold text-primary block mb-1">
                  કેટેગરી ({activeStoreDef.name.split(' (')[0]} Categories) *
                </label>
                <select
                  value={formData.category}
                  onChange={(e) => setFormData({ ...formData, category: e.target.value })}
                  className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs text-primary focus:border-secondary focus:outline-none font-bold"
                >
                  {storeCategories.filter((c) => c !== 'બધા (All)').map((cat) => (
                    <option key={cat} value={cat}>
                      {cat}
                    </option>
                  ))}
                </select>
              </div>

              {/* Prices Row */}
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="font-bold text-primary block mb-1">વેચાણ ભાવ (MRP ₹) *</label>
                  <input
                    type="number"
                    step="0.5"
                    min="0"
                    value={formData.sellingPrice}
                    onChange={(e) =>
                      setFormData({ ...formData, sellingPrice: parseFloat(e.target.value) || 0 })
                    }
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs font-bold text-primary"
                    required
                  />
                </div>
                <div>
                  <label className="font-bold text-primary block mb-1">ખરીદ કિંમત (Cost ₹)</label>
                  <input
                    type="number"
                    step="0.5"
                    min="0"
                    value={formData.costPrice}
                    onChange={(e) =>
                      setFormData({ ...formData, costPrice: parseFloat(e.target.value) || 0 })
                    }
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs text-on-surface-variant"
                  />
                </div>
              </div>

              {/* Stock and Store-Specific Unit of Measure (UOM) Row */}
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <div className="flex items-center justify-between mb-1">
                    <label className="font-bold text-primary block">સ્ટોક જથ્થો (Qty) *</label>
                    {formData.stockQuantity < 5 && (
                      <span className="text-[9px] text-red-600 font-bold">⚠️ &lt; ૫</span>
                    )}
                  </div>
                  <input
                    type="number"
                    min="0"
                    value={formData.stockQuantity}
                    onChange={(e) =>
                      setFormData({ ...formData, stockQuantity: parseInt(e.target.value, 10) || 0 })
                    }
                    className={`w-full p-2.5 border rounded-xl text-xs font-bold ${
                      formData.stockQuantity < 5
                        ? 'bg-red-50 border-red-500 text-red-700'
                        : 'bg-surface-container-low border-outline-variant text-primary'
                    }`}
                    required
                  />
                </div>
                <div>
                  <label className="font-bold text-primary block mb-1">
                    માપન એકમ (Unit of Measure) *
                  </label>
                  <select
                    value={formData.unit}
                    onChange={(e) => setFormData({ ...formData, unit: e.target.value })}
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs text-primary font-bold"
                  >
                    {storeUnits.map((u) => (
                      <option key={u.value} value={u.value}>
                        {u.label}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              {/* Low Stock Threshold & Barcode */}
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="font-bold text-primary block mb-1">ઓછા સ્ટોકની ચેતવણી લિમિટ</label>
                  <input
                    type="number"
                    min="1"
                    value={formData.lowStockThreshold}
                    onChange={(e) =>
                      setFormData({
                        ...formData,
                        lowStockThreshold: parseInt(e.target.value, 10) || 5,
                      })
                    }
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs font-mono"
                  />
                </div>
                <div>
                  <label className="font-bold text-primary block mb-1">બારકોડ / SKU કોડ</label>
                  <input
                    type="text"
                    value={formData.barcode}
                    onChange={(e) => setFormData({ ...formData, barcode: e.target.value })}
                    placeholder="દા.ત. MP-10291"
                    className="w-full p-2.5 bg-surface-container-low border border-outline-variant rounded-xl text-xs font-mono"
                  />
                </div>
              </div>

              {/* Action Buttons */}
              <div className="pt-2 flex gap-2">
                <button
                  type="submit"
                  className="flex-1 py-2.5 bg-secondary text-white font-bold rounded-xl active:scale-95 shadow-xs text-xs cursor-pointer hover:bg-secondary/90"
                >
                  {editingItem ? 'ફેરફાર સાચવો (Update Item)' : 'પ્રોડક્ટ ઉમેરો (Save Item)'}
                </button>
                <button
                  type="button"
                  onClick={() => setIsModalOpen(false)}
                  className="px-4 py-2.5 bg-surface-container text-on-surface-variant font-bold rounded-xl active:scale-95 text-xs cursor-pointer"
                >
                  {t('cancel')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
