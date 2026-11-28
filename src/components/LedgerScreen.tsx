import React, { useState } from 'react';
import { Transaction, MerchantConfig } from '../types';
import { MyPayLogo } from './MyPayLogo';

interface LedgerScreenProps {
  config: MerchantConfig;
  transactions: Transaction[];
  onPlayAnnouncement: (t: Transaction) => void;
}

export const LedgerScreen: React.FC<LedgerScreenProps> = ({
  config,
  transactions,
  onPlayAnnouncement,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [filterPeriod, setFilterPeriod] = useState<'today' | 'yesterday' | 'week' | 'all'>('today');
  const [downloadSuccess, setDownloadSuccess] = useState(false);

  // Current Date Strings
  const now = new Date();
  const todayDateStr = now.toISOString().slice(0, 10);

  const yesterdayDate = new Date();
  yesterdayDate.setDate(yesterdayDate.getDate() - 1);
  const yesterdayDateStr = yesterdayDate.toISOString().slice(0, 10);

  const weekAgoDate = new Date();
  weekAgoDate.setDate(weekAgoDate.getDate() - 7);
  const weekAgoDateStr = weekAgoDate.toISOString().slice(0, 10);

  // Formatted Current Date for Gujarati display
  const formattedTodayGujarati = now.toLocaleDateString('gu-IN', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const formattedTodayEnglish = now.toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });

  // Calculate TODAY'S SALES explicitly aggregated from current date (excluding purchases)
  const todaySuccessfulTx = transactions.filter(
    (t) => t.date === todayDateStr && t.status === 'success' && t.type !== 'buy'
  );
  const todaySalesTotal = todaySuccessfulTx.reduce((acc, t) => acc + t.amount, 0);
  const todayTxCount = todaySuccessfulTx.length;
  const todayAvgTicket = todayTxCount > 0 ? Math.round(todaySalesTotal / todayTxCount) : 0;
  const todayMaxSale = todaySuccessfulTx.reduce((max, t) => Math.max(max, t.amount), 0);

  // Today's Purchases (Stock In)
  const todayPurchases = transactions.filter(
    (t) => t.date === todayDateStr && t.status === 'success' && t.type === 'buy'
  );
  const todayPurchaseTotal = todayPurchases.reduce((acc, t) => acc + t.amount, 0);

  // All-time aggregated stats
  const allTimeSales = transactions.reduce(
    (acc, t) => acc + (t.status === 'success' && t.type !== 'buy' ? t.amount : 0),
    0
  );
  const allTimeCount = transactions.filter((t) => t.status === 'success' && t.type !== 'buy').length;

  // Filter transactions based on selected period & search query
  const filteredTransactions = transactions.filter((t) => {
    // Period Filter
    if (filterPeriod === 'today' && t.date !== todayDateStr) {
      return false;
    }
    if (filterPeriod === 'yesterday' && t.date !== yesterdayDateStr) {
      return false;
    }
    if (filterPeriod === 'week' && t.date < weekAgoDateStr) {
      return false;
    }

    // Search Query Filter
    if (!searchQuery) return true;
    const q = searchQuery.toLowerCase();
    return (
      t.customerName.toLowerCase().includes(q) ||
      t.upiRef.toLowerCase().includes(q) ||
      t.amount.toString().includes(q)
    );
  });

  // Period sales total for the current active filter
  const currentPeriodSales = filteredTransactions
    .filter((t) => t.status === 'success')
    .reduce((acc, t) => acc + t.amount, 0);

  const handleExportCSV = () => {
    const headers = ['ID', 'Customer', 'UPI Ref', 'Date', 'Time', 'Amount (INR)', 'Status'];
    const rows = transactions.map((t) => [
      t.id,
      `"${t.customerName}"`,
      t.upiRef,
      t.date,
      t.time,
      t.amount,
      t.status,
    ]);

    const csvContent =
      'data:text/csv;charset=utf-8,' +
      [headers.join(','), ...rows.map((e) => e.join(','))].join('\n');

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement('a');
    link.setAttribute('href', encodedUri);
    link.setAttribute(
      'download',
      `MyPay_${config.shopName.replace(/\s+/g, '_')}_Sales_Report_${todayDateStr}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);

    setDownloadSuccess(true);
    setTimeout(() => setDownloadSuccess(false), 3000);
  };

  return (
    <div className="flex-1 w-full max-w-4xl mx-auto px-3 md:px-4 pt-16 pb-24 space-y-3.5 select-none font-body-md">
      {/* 1. PRIMARY SUMMARY CARD: TODAY'S TOTAL SALES (આજનું કુલ વેચાણ) */}
      <section className="bg-primary text-white rounded-2xl p-4 md:p-6 shadow-md border-2 border-primary/20 relative overflow-hidden">
        {/* Subtle background watermark */}
        <div className="absolute -right-6 -bottom-6 opacity-10 pointer-events-none text-white">
          <span className="material-symbols-outlined text-[150px]">calendar_today</span>
        </div>

        <div className="relative z-10 space-y-4">
          {/* Top Bar: Date & Status Badge */}
          <div className="flex items-center justify-between flex-wrap gap-2">
            <div className="flex items-center gap-2">
              <MyPayLogo size={32} />
              <div>
                <span className="text-[11px] text-white/80 font-medium block">
                  આજની તારીખ (Current Date) • {formattedTodayEnglish}
                </span>
                <h3 className="font-bold text-xs text-white capitalize">
                  {formattedTodayGujarati}
                </h3>
              </div>
            </div>

            <div className="flex items-center gap-1.5 bg-secondary text-white px-2.5 py-1 rounded-full text-xs font-bold shadow-2xs">
              <span className="relative flex h-2 w-2">
                <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-white opacity-75"></span>
                <span className="relative inline-flex rounded-full h-2 w-2 bg-white"></span>
              </span>
              <span>આજનું લાઈવ વેચાણ</span>
            </div>
          </div>

          {/* Central Sales Amount Display */}
          <div className="flex flex-col sm:flex-row sm:items-baseline justify-between gap-2 pt-1 border-t border-white/10">
            <div>
              <span className="text-xs text-white/80 block font-semibold mb-0.5">
                આજનું કુલ કલેક્શન (Today's Total Sales):
              </span>
              <div className="flex items-baseline gap-1">
                <span className="text-3xl md:text-5xl font-bold font-headline-sm tracking-tight text-white">
                  ₹ {todaySalesTotal.toLocaleString('en-IN')}
                </span>
                <span className="text-sm text-white/70">.00</span>
              </div>
            </div>

            {/* Quick Export CTA */}
            <div className="flex items-center gap-2 pt-1 sm:pt-0">
              <button
                onClick={handleExportCSV}
                type="button"
                className="w-full sm:w-auto inline-flex items-center justify-center gap-1.5 bg-white text-primary font-bold text-xs px-3.5 py-2 rounded-xl hover:bg-slate-100 active:scale-95 transition-all shadow-xs cursor-pointer"
              >
                <span className="material-symbols-outlined text-[17px] text-secondary">
                  {downloadSuccess ? 'check_circle' : 'download'}
                </span>
                <span>{downloadSuccess ? 'રિપોર્ટ ડાઉનલોડ થયો!' : 'રિપોર્ટ એક્સપોર્ટ (CSV)'}</span>
              </button>
            </div>
          </div>

          {/* Aggregated Today's Key Metrics Bento Row */}
          <div className="grid grid-cols-3 gap-2 pt-2 border-t border-white/10">
            {/* Metric 1: Count */}
            <div className="bg-white/10 backdrop-blur-xs p-2.5 rounded-xl border border-white/10">
              <span className="text-[10px] text-white/80 block">આજના વ્યવહારો</span>
              <div className="flex items-baseline justify-between mt-0.5">
                <span className="text-lg md:text-xl font-bold font-headline-sm text-white">
                  {todayTxCount}
                </span>
                <span className="text-[10px] text-white/70">ગ્રાહકો</span>
              </div>
            </div>

            {/* Metric 2: Average Ticket */}
            <div className="bg-white/10 backdrop-blur-xs p-2.5 rounded-xl border border-white/10">
              <span className="text-[10px] text-white/80 block">સરેરાશ બિલ (Avg)</span>
              <div className="flex items-baseline justify-between mt-0.5">
                <span className="text-lg md:text-xl font-bold font-headline-sm text-secondary-fixed">
                  ₹{todayAvgTicket.toLocaleString('en-IN')}
                </span>
                <span className="text-[10px] text-white/70">/ગ્રાહક</span>
              </div>
            </div>

            {/* Metric 3: Highest Single Sale */}
            <div className="bg-white/10 backdrop-blur-xs p-2.5 rounded-xl border border-white/10">
              <span className="text-[10px] text-white/80 block">સર્વોચ્ચ બિલ (Peak)</span>
              <div className="flex items-baseline justify-between mt-0.5">
                <span className="text-lg md:text-xl font-bold font-headline-sm text-amber-300">
                  ₹{todayMaxSale.toLocaleString('en-IN')}
                </span>
                <span className="text-[10px] text-white/70">સૌથી મોટું</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* 2. SEARCH & PERIOD FILTER ROW */}
      <section className="space-y-2.5">
        {/* Search Input */}
        <div className="relative flex items-center">
          <span className="material-symbols-outlined absolute left-3 text-outline text-[20px] pointer-events-none">
            search
          </span>
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full bg-surface-container-lowest text-primary placeholder:text-outline text-xs pl-10 pr-9 py-2.5 rounded-xl border border-outline-variant focus:outline-none focus:border-secondary shadow-2xs"
            placeholder="ગ્રાહકનું નામ, UPI ID અથવા રકમ શોધો..."
          />
          {searchQuery && (
            <button
              onClick={() => setSearchQuery('')}
              className="absolute right-3 text-outline hover:text-primary text-xs"
            >
              ✕
            </button>
          )}
        </div>

        {/* Filter Period Tabs */}
        <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pb-0.5">
          {/* Tab: આજે (Today) */}
          <button
            type="button"
            onClick={() => setFilterPeriod('today')}
            className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-bold transition-all cursor-pointer flex items-center gap-1.5 ${
              filterPeriod === 'today'
                ? 'bg-primary text-white shadow-2xs'
                : 'bg-surface-container-lowest text-on-surface-variant border border-outline-variant hover:bg-surface-container'
            }`}
          >
            {filterPeriod === 'today' && <span className="w-1.5 h-1.5 rounded-full bg-secondary-fixed"></span>}
            <span>આજે ({todayTxCount})</span>
          </button>

          {/* Tab: ગઈકાલે (Yesterday) */}
          <button
            type="button"
            onClick={() => setFilterPeriod('yesterday')}
            className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              filterPeriod === 'yesterday'
                ? 'bg-primary text-white shadow-2xs font-bold'
                : 'bg-surface-container-lowest text-on-surface-variant border border-outline-variant hover:bg-surface-container'
            }`}
          >
            <span>ગઈકાલે (Yesterday)</span>
          </button>

          {/* Tab: આ અઠવાડિયે (Past 7 Days) */}
          <button
            type="button"
            onClick={() => setFilterPeriod('week')}
            className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              filterPeriod === 'week'
                ? 'bg-primary text-white shadow-2xs font-bold'
                : 'bg-surface-container-lowest text-on-surface-variant border border-outline-variant hover:bg-surface-container'
            }`}
          >
            <span>આ અઠવાડિયે (7 Days)</span>
          </button>

          {/* Tab: તમામ ઇતિહાસ (All Time) */}
          <button
            type="button"
            onClick={() => setFilterPeriod('all')}
            className={`shrink-0 px-3.5 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer ${
              filterPeriod === 'all'
                ? 'bg-primary text-white shadow-2xs font-bold'
                : 'bg-surface-container-lowest text-on-surface-variant border border-outline-variant hover:bg-surface-container'
            }`}
          >
            <span>તમામ ઇતિહાસ ({allTimeCount})</span>
          </button>
        </div>
      </section>

      {/* 3. TRANSACTION FEED HEADER */}
      <div className="flex items-center justify-between pt-1 px-1">
        <span className="text-xs font-bold text-primary flex items-center gap-1">
          <span className="material-symbols-outlined text-[16px] text-secondary">receipt_long</span>
          <span>
            {filterPeriod === 'today'
              ? "આજના વ્યવહારો (Today's Transactions)"
              : filterPeriod === 'yesterday'
              ? "ગઈકાલના વ્યવહારો (Yesterday)"
              : filterPeriod === 'week'
              ? 'છેલ્લા ૭ દિવસના વ્યવહારો'
              : 'તમામ વ્યવહારો (All Transactions)'}
          </span>
        </span>
        <span className="text-[11px] text-outline">
          કુલ: <strong>₹{currentPeriodSales.toLocaleString('en-IN')}</strong> ({filteredTransactions.length} રેકોર્ડ્સ)
        </span>
      </div>

      {/* 4. TRANSACTION LIST */}
      <div className="space-y-2">
        {filteredTransactions.length === 0 ? (
          <div className="bg-surface-container-lowest border border-outline-variant rounded-2xl p-8 text-center text-on-surface-variant space-y-2">
            <span className="material-symbols-outlined text-4xl text-outline">search_off</span>
            <p className="font-bold text-xs text-primary">આ સમયગાળામાં કોઈ વ્યવહાર મળ્યો નથી</p>
            <p className="text-[11px] text-outline">
              {filterPeriod === 'today'
                ? 'આજે હજુ સુધી કોઈ પેમેન્ટ મળ્યું નથી. હોમ કાઉન્ટર પરથી QR બનાવો.'
                : 'શોધ શબ્દ અથવા ફિલ્ટર બદલીને ફરી પ્રયાસ કરો.'}
            </p>
          </div>
        ) : (
          filteredTransactions.map((tx) => (
            <article
              key={tx.id}
              onClick={() => onPlayAnnouncement(tx)}
              title="સાઉન્ડબોક્સ અવાજ સાંભળવા માટે ક્લિક કરો"
              className="bg-surface-container-lowest border border-outline-variant/70 rounded-2xl p-3 flex items-center justify-between shadow-2xs hover:border-secondary transition-all active:scale-[0.99] cursor-pointer"
            >
              <div className="flex items-center gap-3">
                <div className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 border ${
                  tx.type === 'buy'
                    ? 'bg-blue-50 text-blue-700 border-blue-200'
                    : 'bg-surface-container text-primary border-outline-variant/40'
                }`}>
                  <span className="material-symbols-outlined text-[20px]">
                    {tx.type === 'buy'
                      ? 'local_shipping'
                      : tx.app === 'PhonePe'
                      ? 'payments'
                      : tx.app === 'GPay'
                      ? 'contactless'
                      : 'point_of_sale'}
                  </span>
                </div>
                <div>
                  <div className="flex items-center gap-1.5 flex-wrap">
                    <h4 className="font-bold text-xs text-primary font-headline-sm">
                      {tx.customerName}
                    </h4>
                    {tx.type === 'buy' ? (
                      <span className="px-1.5 py-0.2 rounded-full bg-blue-100 text-blue-800 text-[9px] font-bold border border-blue-200">
                        ખરીદી (Stock In)
                      </span>
                    ) : (
                      <span className="px-1.5 py-0.2 rounded-full bg-secondary-container text-secondary text-[9px] font-bold">
                        વેચાણ (Sale)
                      </span>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5 text-[11px] text-on-surface-variant mt-0.5">
                    <span className="font-mono text-[10px]">Ref: {tx.upiRef}</span>
                    <span>•</span>
                    <span className="text-outline">{tx.time}</span>
                    {tx.date !== todayDateStr && (
                      <>
                        <span>•</span>
                        <span className="text-[10px] text-outline">{tx.date}</span>
                      </>
                    )}
                    {tx.items && tx.items.length > 0 && (
                      <>
                        <span>•</span>
                        <span className="text-[10px] font-semibold text-primary truncate max-w-[120px]">
                          {tx.items.length} આઇટમ્સ
                        </span>
                      </>
                    )}
                  </div>
                </div>
              </div>

              <div className="text-right pl-2 shrink-0">
                <div className={`font-bold text-sm font-headline-sm ${
                  tx.type === 'buy' ? 'text-blue-700' : 'text-secondary'
                }`}>
                  {tx.type === 'buy' ? '-' : '+'}₹ {tx.amount.toLocaleString('en-IN')}
                </div>
                <div className="flex items-center justify-end gap-1 mt-0.5 text-on-surface-variant text-[10px]">
                  <span className="material-symbols-outlined text-[13px] text-secondary material-symbols-fill">
                    volume_up
                  </span>
                  <span>{tx.announced ? 'ઘોષણા થઈ' : 'સાઉન્ડબોક્સ'}</span>
                </div>
              </div>
            </article>
          ))
        )}
      </div>

      {/* 5. DAILY SETTLEMENT CALLOUT BANNER (SBI Settlement Account) */}
      <div className="p-3 bg-surface-container rounded-xl border border-outline-variant flex items-center justify-between text-on-surface-variant text-xs">
        <div className="flex items-center gap-2">
          <span className="material-symbols-outlined text-[18px] text-secondary material-symbols-fill">
            account_balance
          </span>
          <span className="text-[11px]">
            આજનું વેચાણ સેટલમેન્ટ (SBI 3211187661): <strong>આજે રાત્રે 11:59 PM</strong>
          </span>
        </div>
        <button
          type="button"
          onClick={() =>
            alert(
              `સેટલમેન્ટ બેંક: State Bank of India (SBI)\nખાતા નંબર: 3211187661\nIFSC: sbin0009399\nઆજનું કુલ વેચાણ: ₹${todaySalesTotal}\nસમય: આજે રાત્રે 11:59 PM (Direct IMPS Settlement)`
            )
          }
          className="text-[11px] font-bold text-secondary hover:underline cursor-pointer shrink-0 ml-1"
        >
          વિગતો
        </button>
      </div>
    </div>
  );
};
