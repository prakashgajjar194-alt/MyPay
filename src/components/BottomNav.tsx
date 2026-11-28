import React from 'react';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';

export type NavTab = 'home' | 'inventory' | 'history' | 'plans' | 'admin' | 'settings';

interface BottomNavProps {
  activeTab: NavTab;
  onTabChange: (tab: NavTab) => void;
}

export const BottomNav: React.FC<BottomNavProps> = ({ activeTab, onTabChange }) => {
  const { isSuperAdmin, isAdmin } = useAuth();
  const { t } = useLanguage();
  const hasAdminAccess = isSuperAdmin || isAdmin;

  return (
    <nav className="fixed bottom-0 left-0 w-full z-50 bg-surface-container-lowest border-t border-outline-variant shadow-lg select-none">
      <div className="w-full max-w-md md:max-w-xl mx-auto flex justify-between items-center px-1 py-1">
        {/* Tab 1: હોમ (POS) */}
        <button
          onClick={() => onTabChange('home')}
          className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer ${
            activeTab === 'home'
              ? 'bg-secondary-container/80 text-on-secondary-container'
              : 'text-on-surface-variant hover:bg-surface-container'
          }`}
          title="હોમ - ઝડપી UPI POS"
        >
          <span
            className="material-symbols-outlined text-[19px]"
            style={{ fontVariationSettings: activeTab === 'home' ? "'FILL' 1" : "'FILL' 0" }}
          >
            point_of_sale
          </span>
          <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'home' ? 'font-bold' : 'font-medium'}`}>
            {t('home_tab')}
          </span>
        </button>

        {/* Tab 2: ઇન્વેન્ટરી (Inventory) */}
        <button
          onClick={() => onTabChange('inventory')}
          className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer relative ${
            activeTab === 'inventory'
              ? 'bg-secondary-container/80 text-on-secondary-container'
              : 'text-on-surface-variant hover:bg-surface-container'
          }`}
          title="ઇન્વેન્ટરી અને સ્ટોક મેનેજમેન્ટ"
        >
          <span
            className="material-symbols-outlined text-[19px]"
            style={{ fontVariationSettings: activeTab === 'inventory' ? "'FILL' 1" : "'FILL' 0" }}
          >
            inventory_2
          </span>
          <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'inventory' ? 'font-bold' : 'font-medium'}`}>
            {t('inventory_tab')}
          </span>
        </button>

        {/* Tab 3: હિસ્ટ્રી (Ledger) */}
        <button
          onClick={() => onTabChange('history')}
          className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer ${
            activeTab === 'history'
              ? 'bg-secondary-container/80 text-on-secondary-container'
              : 'text-on-surface-variant hover:bg-surface-container'
          }`}
          title="ટ્રાન્ઝેક્શન હિસ્ટ્રી અને લેજર"
        >
          <span
            className="material-symbols-outlined text-[19px]"
            style={{ fontVariationSettings: activeTab === 'history' ? "'FILL' 1" : "'FILL' 0" }}
          >
            receipt_long
          </span>
          <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'history' ? 'font-bold' : 'font-medium'}`}>
            {t('history_tab')}
          </span>
        </button>

        {/* Tab 4: પ્લાન્સ & SBI (Plans & SBI Bank) */}
        <button
          onClick={() => onTabChange('plans')}
          className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer ${
            activeTab === 'plans'
              ? 'bg-secondary-container/80 text-on-secondary-container'
              : 'text-on-surface-variant hover:bg-surface-container'
          }`}
          title="સબ્સ્ક્રિપ્શન પ્લાન્સ અને SBI પેમેન્ટ"
        >
          <span
            className="material-symbols-outlined text-[19px]"
            style={{ fontVariationSettings: activeTab === 'plans' ? "'FILL' 1" : "'FILL' 0" }}
          >
            card_membership
          </span>
          <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'plans' ? 'font-bold' : 'font-medium'}`}>
            {t('plans_tab')}
          </span>
        </button>

        {/* Tab 5: સુપર એડમિન / એડમિન (STRICTLY ONLY SHOWN IN ADMIN LOGIN) */}
        {hasAdminAccess && (
          <button
            onClick={() => onTabChange('admin')}
            className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer relative ${
              activeTab === 'admin'
                ? isSuperAdmin
                  ? 'bg-amber-100 text-amber-900 border border-amber-300'
                  : 'bg-secondary-container/80 text-on-secondary-container'
                : 'text-on-surface-variant hover:bg-surface-container'
            }`}
            title={isSuperAdmin ? 'સુપર એડમિન કંટ્રોલ રૂમ' : 'એડમિન પોર્ટલ'}
          >
            <span
              className={`material-symbols-outlined text-[19px] ${
                isSuperAdmin ? 'text-amber-700' : 'text-secondary'
              }`}
              style={{ fontVariationSettings: activeTab === 'admin' ? "'FILL' 1" : "'FILL' 0" }}
            >
              {isSuperAdmin ? 'shield_person' : 'verified_user'}
            </span>
            <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'admin' ? 'font-bold' : 'font-medium'}`}>
              {isSuperAdmin ? 'સુપર' : t('admin_tab')}
            </span>
            {isSuperAdmin && (
              <span className="absolute top-1 right-2 w-1.5 h-1.5 rounded-full bg-amber-500 ring-2 ring-white"></span>
            )}
          </button>
        )}

        {/* Tab: સેટિંગ્સ (Settings) */}
        <button
          onClick={() => onTabChange('settings')}
          className={`flex-1 flex flex-col items-center justify-center py-1 rounded-xl transition-all duration-150 active:scale-95 cursor-pointer ${
            activeTab === 'settings'
              ? 'bg-secondary-container/80 text-on-secondary-container'
              : 'text-on-surface-variant hover:bg-surface-container'
          }`}
          title="દુકાન પ્રોફાઇલ અને સેટિંગ્સ"
        >
          <span
            className="material-symbols-outlined text-[19px]"
            style={{ fontVariationSettings: activeTab === 'settings' ? "'FILL' 1" : "'FILL' 0" }}
          >
            settings
          </span>
          <span className={`text-[9px] mt-0.5 leading-tight ${activeTab === 'settings' ? 'font-bold' : 'font-medium'}`}>
            {t('settings_tab')}
          </span>
        </button>
      </div>
    </nav>
  );
};
