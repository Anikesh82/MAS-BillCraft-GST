'use client';

import React, { useMemo, useState } from 'react';
import { InvoiceRecord } from '@/lib/types';
import { calculateBillTotals, formatDateDMY, formatMoney } from '@/lib/billingMath';
import { ArrowUpRight, FileText, TrendingUp } from 'lucide-react';

interface DashboardViewProps {
  bills: InvoiceRecord[];
  defaultCurrency: string;
  onCreateNew: () => void;
  onOpenBill: (bill: InvoiceRecord) => void;
}

export function DashboardView({
  bills,
  defaultCurrency,
  onCreateNew,
  onOpenBill,
}: DashboardViewProps) {
  const currencies = useMemo(() => {
    const set = new Set<string>([defaultCurrency || 'INR']);
    bills.forEach((b) => set.add(b.currencyCode || 'INR'));
    return Array.from(set);
  }, [bills, defaultCurrency]);

  const [selectedCurrency, setSelectedCurrency] = useState(defaultCurrency || 'INR');
  const [monthsRange, setMonthsRange] = useState<6 | 12>(6);

  const filteredBills = useMemo(
    () =>
      bills.filter(
        (b) => (b.currencyCode || 'INR') === selectedCurrency && b.status !== 'VOID'
      ),
    [bills, selectedCurrency]
  );

  const stats = useMemo(() => {
    let totalRevenue = 0;
    let totalPaid = 0;
    let totalPending = 0;
    let totalTax1 = 0;
    let totalTax2 = 0;

    for (const bill of filteredBills) {
      const t = calculateBillTotals(bill);
      totalRevenue += t.grandTotal;
      totalTax1 += t.tax1Amount;
      totalTax2 += t.tax2Amount;
      if (bill.status === 'PAID') {
        totalPaid += t.grandTotal;
      } else {
        totalPending += t.grandTotal;
      }
    }
    return {
      totalRevenue,
      totalPaid,
      totalPending,
      totalTax1,
      totalTax2,
      count: filteredBills.length,
    };
  }, [filteredBills]);

  const monthlySeries = useMemo(() => {
    const now = new Date();
    const buckets: { key: string; label: string; value: number }[] = [];
    for (let i = monthsRange - 1; i >= 0; i--) {
      const d = new Date(now.getFullYear(), now.getMonth() - i, 1);
      const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
      const label = d.toLocaleDateString('en-US', { month: 'short' });
      buckets.push({ key, label, value: 0 });
    }
    for (const bill of filteredBills) {
      const monthKey = (bill.date || '').slice(0, 7);
      const bucket = buckets.find((b) => b.key === monthKey);
      if (bucket) {
        bucket.value += calculateBillTotals(bill).grandTotal;
      }
    }
    const maxVal = Math.max(...buckets.map((b) => b.value), 1);
    return { buckets, maxVal };
  }, [filteredBills, monthsRange]);

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      {/* Matte Charcoal Hero Ledger Card */}
      <div className="bg-ink-950 text-paper-100 rounded-xl p-6 sm:p-7 border border-ink-800">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <span className="text-[11px] font-semibold uppercase tracking-[0.18em] text-paper-300">
              Revenue Ledger ({selectedCurrency})
            </span>
            <div className="text-3xl sm:text-4xl font-bold tracking-tight text-white tabular-nums mt-1">
              {formatMoney(stats.totalRevenue, selectedCurrency)}
            </div>
            <p className="text-xs text-paper-300 mt-1.5">
              {stats.count} invoice{stats.count === 1 ? '' : 's'} recorded in this browser
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {currencies.length > 1 && (
              <select
                value={selectedCurrency}
                onChange={(e) => setSelectedCurrency(e.target.value)}
                className="px-3 py-2 text-xs font-medium rounded-lg bg-ink-900 border border-ink-700 text-paper-100"
              >
                {currencies.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            )}
            <button
              type="button"
              onClick={onCreateNew}
              className="px-4 py-2 rounded-lg text-xs font-semibold bg-paper-100 text-ink-950 hover:bg-white transition inline-flex items-center gap-1.5"
            >
              Create New Bill
              <ArrowUpRight className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mt-6 pt-5 border-t border-ink-800">
          <div>
            <div className="text-[11px] uppercase tracking-wider text-paper-300">Collected</div>
            <div className="text-lg font-semibold text-white tabular-nums mt-0.5">
              {formatMoney(stats.totalPaid, selectedCurrency)}
            </div>
          </div>
          <div>
            <div className="text-[11px] uppercase tracking-wider text-paper-300">Pending</div>
            <div className="text-lg font-semibold text-umber-500 tabular-nums mt-0.5">
              {formatMoney(stats.totalPending, selectedCurrency)}
            </div>
          </div>
          <div>
            <div className="text-[11px] uppercase tracking-wider text-paper-300">Tax 1 (CGST/VAT)</div>
            <div className="text-lg font-semibold text-paper-100 tabular-nums mt-0.5">
              {formatMoney(stats.totalTax1, selectedCurrency)}
            </div>
          </div>
          <div>
            <div className="text-[11px] uppercase tracking-wider text-paper-300">Tax 2 (SGST)</div>
            <div className="text-lg font-semibold text-paper-100 tabular-nums mt-0.5">
              {formatMoney(stats.totalTax2, selectedCurrency)}
            </div>
          </div>
        </div>
      </div>

      {/* Monthly Bar Chart */}
      <div className="bg-white rounded-xl border border-paper-300 p-5">
        <div className="flex items-center justify-between gap-3 mb-5">
          <div className="flex items-center gap-2">
            <TrendingUp className="w-4 h-4 text-ink-700" />
            <div>
              <h3 className="text-sm font-semibold text-ink-950">Monthly Billing Volume</h3>
              <p className="text-xs text-ink-500">Gross invoiced totals by issue month</p>
            </div>
          </div>
          <div className="flex items-center gap-1 bg-paper-100 p-1 rounded-lg border border-paper-300">
            {([6, 12] as const).map((range) => (
              <button
                key={range}
                type="button"
                onClick={() => setMonthsRange(range)}
                className={`px-2.5 py-1 rounded text-xs font-medium transition ${
                  monthsRange === range
                    ? 'bg-ink-900 text-white'
                    : 'text-ink-600 hover:text-ink-950'
                }`}
              >
                {range}M
              </button>
            ))}
          </div>
        </div>

        <div className="h-44 flex items-end gap-2 sm:gap-3 pt-4">
          {monthlySeries.buckets.map((bucket, idx) => {
            const pct = Math.max(4, Math.round((bucket.value / monthlySeries.maxVal) * 100));
            const isLatest = idx === monthlySeries.buckets.length - 1;
            return (
              <div key={bucket.key} className="flex-1 flex flex-col items-center gap-1.5 h-full justify-end">
                <span className="text-[10px] font-mono text-ink-500 hidden sm:block truncate max-w-full">
                  {bucket.value > 0 ? Math.round(bucket.value).toLocaleString() : '—'}
                </span>
                <div className="w-full flex items-end justify-center flex-1">
                  <div
                    style={{ height: `${bucket.value > 0 ? pct : 3}%` }}
                    title={`${bucket.label}: ${formatMoney(bucket.value, selectedCurrency)}`}
                    className={`w-full max-w-[38px] rounded-t transition-all ${
                      bucket.value === 0
                        ? 'bg-paper-200'
                        : isLatest
                          ? 'bg-ink-900'
                          : 'bg-ink-500 hover:bg-ink-800'
                    }`}
                  />
                </div>
                <span className="text-[11px] font-medium text-ink-600">{bucket.label}</span>
              </div>
            );
          })}
        </div>
      </div>

      {/* Recent Invoices */}
      <div className="bg-white rounded-xl border border-paper-300 overflow-hidden">
        <div className="px-5 py-4 border-b border-paper-200 flex items-center justify-between">
          <h3 className="text-sm font-semibold text-ink-950">Recent Invoices</h3>
          <span className="text-xs text-ink-500">Latest {Math.min(6, bills.length)} issued</span>
        </div>

        {bills.length === 0 ? (
          <div className="py-12 px-6 text-center">
            <FileText className="w-8 h-8 text-ink-400 mx-auto mb-2" />
            <p className="text-sm font-medium text-ink-800">No invoices logged yet</p>
            <p className="text-xs text-ink-500 mt-1">
              Issue your first GST bill to populate revenue analytics and tax totals.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-paper-200">
            {bills.slice(0, 6).map((bill) => {
              const t = calculateBillTotals(bill);
              const isVoid = bill.status === 'VOID';
              return (
                <button
                  key={bill.id}
                  type="button"
                  onClick={() => onOpenBill(bill)}
                  className="w-full px-5 py-3.5 flex items-center justify-between gap-4 hover:bg-paper-50 transition text-left"
                >
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="font-mono text-xs font-semibold text-ink-950">
                        {bill.invoiceNo}
                      </span>
                      <span
                        className={`px-2 py-0.5 rounded text-[10px] font-semibold uppercase ${
                          bill.status === 'PAID'
                            ? 'bg-paper-200 text-ink-900'
                            : isVoid
                              ? 'bg-paper-200 text-ink-500'
                              : 'bg-umber-100 text-umber-700'
                        }`}
                      >
                        {bill.status}
                      </span>
                      {bill.isNonGst && (
                        <span className="px-2 py-0.5 rounded text-[10px] font-semibold uppercase bg-paper-100 text-ink-700 border border-paper-300">
                          Non-GST
                        </span>
                      )}
                    </div>
                    <div className="text-sm text-ink-700 truncate mt-0.5">
                      {bill.ref.accountName || 'Unnamed Client'}
                    </div>
                  </div>
                  <div className="text-right shrink-0">
                    <div
                      className={`text-sm font-semibold tabular-nums ${
                        isVoid ? 'line-through text-ink-400' : 'text-ink-950'
                      }`}
                    >
                      {formatMoney(t.grandTotal, bill.currencyCode)}
                    </div>
                    <div className="text-xs text-ink-500">{formatDateDMY(bill.date)}</div>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
