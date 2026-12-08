'use client';

import React, { useMemo, useState } from 'react';
import { InvoiceRecord } from '@/lib/types';
import { calculateBillTotals, formatDateDMY, formatMoney } from '@/lib/billingMath';
import { exportBillsCsv } from '@/lib/storage';
import {
  CheckCircle2,
  Clock,
  Copy,
  Download,
  ExternalLink,
  Search,
  Trash2,
} from 'lucide-react';

interface HistoryViewProps {
  bills: InvoiceRecord[];
  onOpenBill: (bill: InvoiceRecord) => void;
  onDuplicateBill: (bill: InvoiceRecord) => void;
  onToggleStatus: (billId: string) => void;
  onDeleteBill: (billId: string) => void;
}

export function HistoryView({
  bills,
  onOpenBill,
  onDuplicateBill,
  onToggleStatus,
  onDeleteBill,
}: HistoryViewProps) {
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'PAID' | 'PENDING'>('ALL');
  const [pendingDelete, setPendingDelete] = useState<InvoiceRecord | null>(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return bills.filter((bill) => {
      if (statusFilter === 'PAID' && bill.status !== 'PAID') return false;
      if (statusFilter === 'PENDING' && bill.status === 'PAID') return false;
      if (!q) return true;
      const matchItems = bill.items.some((i) => i.description.toLowerCase().includes(q));
      return (
        bill.invoiceNo.toLowerCase().includes(q) ||
        bill.ref.accountName.toLowerCase().includes(q) ||
        bill.ref.gstNo.toLowerCase().includes(q) ||
        matchItems
      );
    });
  }, [bills, query, statusFilter]);

  return (
    <div className="max-w-6xl mx-auto space-y-4">
      <div className="bg-white rounded-xl border border-paper-300 p-4 sm:p-5 flex flex-col md:flex-row md:items-center justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-ink-950">Issued Bill History</h2>
          <p className="text-xs text-ink-500">
            Search, toggle Paid status, reprint any PDF template, duplicate into the next sequence, or export CSV.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative flex-1 sm:w-60">
            <Search className="w-3.5 h-3.5 text-ink-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search bill #, client, item..."
              className="w-full pl-8 pr-3 py-1.5 text-sm rounded-lg border border-paper-300 bg-white focus:outline-none focus:ring-2 focus:ring-ink-900"
            />
          </div>
          <div className="flex items-center bg-paper-100 p-0.5 rounded-lg border border-paper-300 text-xs">
            {(['ALL', 'PENDING', 'PAID'] as const).map((tab) => (
              <button
                key={tab}
                type="button"
                onClick={() => setStatusFilter(tab)}
                className={`px-2.5 py-1 rounded-md font-medium transition ${
                  statusFilter === tab
                    ? 'bg-ink-900 text-white'
                    : 'text-ink-600 hover:text-ink-950'
                }`}
              >
                {tab}
              </button>
            ))}
          </div>
          <button
            type="button"
            disabled={bills.length === 0}
            onClick={() => exportBillsCsv(filtered)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-paper-300 text-ink-800 hover:bg-paper-100 disabled:opacity-40 transition"
          >
            <Download className="w-3.5 h-3.5" />
            Export CSV
          </button>
        </div>
      </div>

      <div className="bg-white rounded-xl border border-paper-300 overflow-hidden">
        {filtered.length === 0 ? (
          <div className="py-14 px-6 text-center">
            <p className="text-sm font-medium text-ink-800">No invoices found</p>
            <p className="text-xs text-ink-500 mt-1">
              {bills.length === 0
                ? 'Issue your first bill to log it in History automatically.'
                : 'Try adjusting your search or status filter.'}
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-paper-50 border-b border-paper-300 text-[11px] uppercase tracking-wider text-ink-500">
                  <th className="py-3 px-4 font-semibold">Invoice No.</th>
                  <th className="py-3 px-4 font-semibold">Date</th>
                  <th className="py-3 px-4 font-semibold">Client</th>
                  <th className="py-3 px-4 font-semibold">Status</th>
                  <th className="py-3 px-4 font-semibold text-right">Tax</th>
                  <th className="py-3 px-4 font-semibold text-right">Grand Total</th>
                  <th className="py-3 px-4 font-semibold text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-paper-200 text-sm">
                {filtered.map((bill) => {
                  const t = calculateBillTotals(bill);
                  const totalTax = t.tax1Amount + t.tax2Amount;
                  return (
                    <tr key={bill.id} className="hover:bg-paper-50/70 transition">
                      <td className="py-3 px-4 font-mono text-xs font-semibold text-ink-950 whitespace-nowrap">
                        {bill.invoiceNo}
                      </td>
                      <td className="py-3 px-4 text-xs text-ink-600 whitespace-nowrap">
                        {formatDateDMY(bill.date)}
                      </td>
                      <td className="py-3 px-4">
                        <div className="font-medium text-ink-950 truncate max-w-[220px]">
                          {bill.ref.accountName || 'Unnamed Client'}
                        </div>
                        {bill.ref.gstNo && (
                          <div className="text-[11px] font-mono text-ink-500">{bill.ref.gstNo}</div>
                        )}
                      </td>
                      <td className="py-3 px-4">
                        <button
                          type="button"
                          onClick={() => onToggleStatus(bill.id)}
                          title="Click to toggle Paid / Pending"
                          className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold transition ${
                            bill.status === 'PAID'
                              ? 'bg-paper-200 text-ink-900 hover:bg-paper-300'
                              : 'bg-umber-100 text-umber-700 hover:bg-umber-500/20'
                          }`}
                        >
                          {bill.status === 'PAID' ? (
                            <CheckCircle2 className="w-3 h-3" />
                          ) : (
                            <Clock className="w-3 h-3" />
                          )}
                          {bill.status}
                        </button>
                      </td>
                      <td className="py-3 px-4 text-right text-xs text-ink-600 tabular-nums whitespace-nowrap">
                        {formatMoney(totalTax, bill.currencyCode)}
                      </td>
                      <td className="py-3 px-4 text-right font-semibold text-ink-950 tabular-nums whitespace-nowrap">
                        {formatMoney(t.grandTotal, bill.currencyCode, bill.roundOff ? 0 : 2)}
                      </td>
                      <td className="py-3 px-4 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => onOpenBill(bill)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium bg-paper-100 hover:bg-ink-900 text-ink-800 hover:text-white transition"
                          >
                            <ExternalLink className="w-3 h-3" />
                            Open
                          </button>
                          <button
                            type="button"
                            onClick={() => onDuplicateBill(bill)}
                            title="Duplicate into next bill number"
                            className="p-1.5 rounded-md text-ink-500 hover:bg-paper-100 hover:text-ink-950"
                          >
                            <Copy className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setPendingDelete(bill)}
                            title="Delete invoice"
                            className="p-1.5 rounded-md text-ink-500 hover:bg-paper-100 hover:text-red-700"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Confirmation Modal */}
      {pendingDelete && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink-950/50 p-4">
          <div className="bg-white rounded-xl max-w-sm w-full p-5 border border-paper-300 shadow-xl">
            <h3 className="text-sm font-semibold text-ink-950">Delete Invoice?</h3>
            <p className="text-xs text-ink-600 mt-1.5 leading-relaxed">
              Remove <strong className="font-mono text-ink-950">{pendingDelete.invoiceNo}</strong>{' '}
              from your local browser history? This action cannot be undone.
            </p>
            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setPendingDelete(null)}
                className="px-3.5 py-2 text-xs font-medium rounded-lg border border-paper-300 text-ink-700 hover:bg-paper-100"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onDeleteBill(pendingDelete.id);
                  setPendingDelete(null);
                }}
                className="px-3.5 py-2 text-xs font-semibold rounded-lg bg-red-700 hover:bg-red-800 text-white"
              >
                Delete
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
