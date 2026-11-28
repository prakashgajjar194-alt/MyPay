import {
  collection,
  doc,
  updateDoc,
  setDoc,
  addDoc,
  onSnapshot,
  getDocs,
  serverTimestamp,
} from 'firebase/firestore';
import { db } from './firebase';
import { InventoryItem } from '../types';

export const STORAGE_KEY_INVENTORY = 'mypay_inventory_v1';

export enum FirestoreOperationType {
  CREATE = 'create',
  UPDATE = 'update',
  DELETE = 'delete',
  LIST = 'list',
  GET = 'get',
  WRITE = 'write',
}

export function handleFirestoreError(error: unknown, operationType: FirestoreOperationType, path: string | null) {
  const errInfo = {
    error: error instanceof Error ? error.message : String(error),
    operationType,
    path,
  };
  console.error('Firestore Error:', JSON.stringify(errInfo));
}

/**
 * Deduct inventory stock for sold items in a Sell Bill.
 * Updates Firestore collection 'inventory' and local storage cache.
 */
export async function deductInventoryStock(
  soldItems: Array<{ id: string; qty: number; name?: string }>
): Promise<{ updatedItems: Array<{ id: string; name: string; oldStock: number; newStock: number; unit?: string }> }> {
  const today = new Date().toISOString().slice(0, 10);
  const updatedRecords: Array<{ id: string; name: string; oldStock: number; newStock: number; unit?: string }> = [];

  // Read current cached items
  let currentItems: InventoryItem[] = [];
  try {
    const raw = localStorage.getItem(STORAGE_KEY_INVENTORY);
    if (raw) currentItems = JSON.parse(raw);
  } catch (e) {
    console.warn('Failed reading inventory cache:', e);
  }

  for (const sold of soldItems) {
    const itemIndex = currentItems.findIndex((i) => i.id === sold.id);
    let oldStock = 0;
    let newStock = 0;
    let itemName = sold.name || 'પ્રોડક્ટ';
    let itemUnit = 'નંગ';

    if (itemIndex >= 0) {
      const item = currentItems[itemIndex];
      oldStock = item.stockQuantity || 0;
      newStock = Math.max(0, oldStock - sold.qty);
      itemName = item.name;
      itemUnit = item.unit || 'નંગ';

      currentItems[itemIndex] = {
        ...item,
        stockQuantity: newStock,
        updatedAt: today,
      };
    }

    updatedRecords.push({
      id: sold.id,
      name: itemName,
      oldStock,
      newStock,
      unit: itemUnit,
    });

    // Update in Firestore
    try {
      await updateDoc(doc(db, 'inventory', sold.id), {
        stockQuantity: newStock,
        updatedAt: today,
      });
    } catch (err) {
      handleFirestoreError(err, FirestoreOperationType.UPDATE, `inventory/${sold.id}`);
    }
  }

  // Update local cache immediately
  try {
    localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify(currentItems));
  } catch (e) {
    console.warn('Failed writing inventory cache:', e);
  }

  return { updatedItems: updatedRecords };
}

/**
 * Add / Increase inventory stock for purchased items (Buy / Purchase / Stock In).
 * Updates Firestore collection 'inventory' and local storage cache.
 */
export async function addInventoryStock(
  itemId: string,
  addedQty: number,
  costPrice?: number,
  sellingPrice?: number
): Promise<{ success: boolean; item?: InventoryItem; oldStock: number; newStock: number }> {
  const today = new Date().toISOString().slice(0, 10);
  let currentItems: InventoryItem[] = [];
  try {
    const raw = localStorage.getItem(STORAGE_KEY_INVENTORY);
    if (raw) currentItems = JSON.parse(raw);
  } catch (e) {
    console.warn('Failed reading inventory cache:', e);
  }

  const itemIndex = currentItems.findIndex((i) => i.id === itemId);
  let oldStock = 0;
  let newStock = addedQty;
  let updatedTargetItem: InventoryItem | undefined;

  if (itemIndex >= 0) {
    const target = currentItems[itemIndex];
    oldStock = target.stockQuantity || 0;
    newStock = oldStock + addedQty;

    updatedTargetItem = {
      ...target,
      stockQuantity: newStock,
      costPrice: costPrice !== undefined && costPrice > 0 ? costPrice : target.costPrice,
      sellingPrice: sellingPrice !== undefined && sellingPrice > 0 ? sellingPrice : target.sellingPrice,
      updatedAt: today,
    };
    currentItems[itemIndex] = updatedTargetItem;
  }

  // Update local cache
  try {
    localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify(currentItems));
  } catch (e) {
    console.warn('Failed saving cache:', e);
  }

  // Update Firestore
  try {
    const updatePayload: Record<string, any> = {
      stockQuantity: newStock,
      updatedAt: today,
    };
    if (costPrice !== undefined && costPrice > 0) {
      updatePayload.costPrice = costPrice;
    }
    if (sellingPrice !== undefined && sellingPrice > 0) {
      updatePayload.sellingPrice = sellingPrice;
    }

    await updateDoc(doc(db, 'inventory', itemId), updatePayload);
  } catch (err) {
    handleFirestoreError(err, FirestoreOperationType.UPDATE, `inventory/${itemId}`);
  }

  return {
    success: true,
    item: updatedTargetItem,
    oldStock,
    newStock,
  };
}

/**
 * Quick create a new inventory item with stock during Buy / Purchase flow
 */
export async function createItemWithStock(
  itemData: Omit<InventoryItem, 'id'>
): Promise<InventoryItem> {
  const today = new Date().toISOString().slice(0, 10);
  const newItemId = `item-${Date.now()}`;
  const newItem: InventoryItem = {
    ...itemData,
    id: newItemId,
    updatedAt: today,
  };

  // Save to Firestore
  try {
    await setDoc(doc(db, 'inventory', newItemId), {
      ...newItem,
      createdAt: serverTimestamp(),
    });
  } catch (err) {
    handleFirestoreError(err, FirestoreOperationType.CREATE, `inventory/${newItemId}`);
  }

  // Update local cache
  try {
    const raw = localStorage.getItem(STORAGE_KEY_INVENTORY);
    const list: InventoryItem[] = raw ? JSON.parse(raw) : [];
    list.unshift(newItem);
    localStorage.setItem(STORAGE_KEY_INVENTORY, JSON.stringify(list));
  } catch (e) {
    console.warn('Failed saving new item to cache:', e);
  }

  return newItem;
}
