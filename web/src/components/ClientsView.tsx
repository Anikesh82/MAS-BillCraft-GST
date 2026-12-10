'use client';

import React, { useMemo, useState } from 'react';
import { ClientRef, InvoiceRecord } from '@/lib/types';
import { calculateBillTotals, formatMoney, validateGstin, validatePan } from '@/lib/billingMath';
import { FilePlus2, Pencil, Plus, Search, Trash2, Users, X } from 'lucide-react';

interface ClientsViewProps {
  clients: ClientRef[];
  bills: InvoiceRecord[];
  defaultCurrency: string;
  onSaveClient: (client: ClientRef) => void;
  onDeleteClient: (clientId: string) => void;
  onBillClient: (client: ClientRef) => void;
}

const EMPTY_CLIENT: ClientRef = {
  accountName: '',
  registeredAddress: '',
  pan: '',
  gstNo: '',
  shippingAddress: '',
  phone: '',
  email: '',
};

export function ClientsView({
  clients,
  bills,
  defaultCurrency,
  onSaveClient,
  onDeleteClient,
  onBillClient,
}: ClientsViewProps) {
  const [query, setQuery] = useState('');
  const [editing, setEditing] = useState<ClientRef | null>(null);
  const [error, setError] = useState<string | null>(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return clients;
    return clients.filter(
      (c) =>
        c.accountName.toLowerCase().includes(q) ||
        c.gstNo.toLowerCase().includes(q) ||
        c.pan.toLowerCase().includes(q) ||
        (c.phone || '').toLowerCase().includes(q)
    );
  }, [clients, query]);

  const clientTotals = useMemo(() => {
    const map = new Map<string, { count: number; total: number }>();
    for (const bill of bills) {
      if (bill.status === 'VOID') continue;
      const key = bill.ref.accountName.trim().toLowerCase();
      if (!key) continue;
      const prev = map.get(key) ?? { count: 0, total: 0 };
      prev.count += 1;
      prev.total += calculateBillTotals(bill).grandTotal;
      map.set(key, prev);
    }
    return map;
  }, [bills]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!editing) return;
    if (!editing.accountName.trim()) {
      setError('Client / Account Name is required.');
      return;
    }
    const gErr = validateGstin(editing.gstNo);
    if (gErr) {
      setError(gErr);
      return;
    }
    const pErr = validatePan(editing.pan);
    if (pErr) {
      setError(pErr);
      return;
    }
    onSaveClient({
      ...editing,
      id: editing.id || `cli_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      accountName: editing.accountName.trim(),
      gstNo: editing.gstNo.trim().toUpperCase(),
      pan: editing.pan.trim().toUpperCase(),
    });
    setEditing(null);
    setError(null);
  };

  return (
    <div className="max-w-6xl mx-auto space-y-4">
      {/* Header Bar */}
      <div className="bg-white rounded-xl border border-paper-300 p-4 sm:p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-ink-950">Client Directory</h2>
          <p className="text-xs text-ink-500">
            Save GSTIN, PAN, and addresses once for instant one-click invoice autofill.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative flex-1 sm:w-64">
            <Search className="w-3.5 h-3.5 text-ink-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search client, GSTIN, PAN..."
              className="w-full pl-8 pr-3 py-1.5 text-sm rounded-lg border border-paper-300 bg-white focus:outline-none focus:ring-2 focus:ring-ink-900"
            />
          </div>
          <button
            type="button"
            onClick={() => {
              setEditing({ ...EMPTY_CLIENT });
              setError(null);
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-semibold bg-ink-900 hover:bg-ink-800 text-white transition"
          >
            <Plus className="w-3.5 h-3.5" />
            Add Client
          </button>
        </div>
      </div>

      {/* Clients Grid */}
      {filtered.length === 0 ? (
        <div className="bg-white rounded-xl border border-paper-300 py-14 px-6 text-center">
          <Users className="w-8 h-8 text-ink-400 mx-auto mb-2" />
          <p className="text-sm font-medium text-ink-800">
            {clients.length === 0 ? 'No saved clients yet' : 'No matching clients found'}
          </p>
          <p className="text-xs text-ink-500 mt-1">
            Add clients here or click &ldquo;Save&rdquo; while drafting any bill.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {filtered.map((client) => {
            const summary = clientTotals.get(client.accountName.trim().toLowerCase());
            return (
              <div
                key={client.id}
                className="bg-white rounded-xl border border-paper-300 p-4 flex flex-col justify-between gap-4"
              >
                <div className="space-y-1.5">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="text-sm font-semibold text-ink-950">{client.accountName}</h3>
                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() => {
                          setEditing({ ...client });
                          setError(null);
                        }}
                        className="p-1.5 rounded hover:bg-paper-100 text-ink-500 hover:text-ink-950"
                        aria-label="Edit client"
                      >
                        <Pencil className="w-3.5 h-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => client.id && onDeleteClient(client.id)}
                        className="p-1.5 rounded hover:bg-paper-100 text-ink-500 hover:text-red-700"
                        aria-label="Delete client"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  </div>
                  {client.registeredAddress && (
                    <p className="text-xs text-ink-600 line-clamp-2">{client.registeredAddress}</p>
                  )}
                  <div className="pt-1 space-y-0.5 text-[11px] font-mono text-ink-600">
                    {client.gstNo && <div>GSTIN: {client.gstNo}</div>}
                    {client.pan && <div>PAN: {client.pan}</div>}
                  </div>
                </div>

                <div className="pt-3 border-t border-paper-200 flex items-center justify-between gap-2">
                  <div className="text-xs text-ink-500">
                    {summary ? (
                      <>
                        <span className="font-semibold text-ink-900 tabular-nums">
                          {formatMoney(summary.total, defaultCurrency)}
                        </span>{' '}
                        ({summary.count} bill{summary.count === 1 ? '' : 's'})
                      </>
                    ) : (
                      <span>No bills yet</span>
                    )}
                  </div>
                  <button
                    type="button"
                    onClick={() => onBillClient(client)}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-medium bg-paper-100 hover:bg-ink-900 text-ink-900 hover:text-white border border-paper-300 transition"
                  >
                    <FilePlus2 className="w-3.5 h-3.5" />
                    Bill Client
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Add / Edit Modal */}
      {editing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink-950/50 p-4">
          <div className="bg-white rounded-xl max-w-lg w-full border border-paper-300 shadow-xl overflow-hidden">
            <div className="px-5 py-4 border-b border-paper-200 flex items-center justify-between">
              <h3 className="text-sm font-semibold text-ink-950">
                {editing.id ? 'Edit Client' : 'Add New Client'}
              </h3>
              <button
                type="button"
                onClick={() => setEditing(null)}
                className="p-1 text-ink-500 hover:text-ink-950"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form onSubmit={handleSubmit} className="p-5 space-y-3">
              {error && (
                <div className="p-2.5 rounded-lg bg-red-50 border border-red-200 text-xs text-red-800">
                  {error}
                </div>
              )}
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Account / Company Name *
                </label>
                <input
                  type="text"
                  required
                  value={editing.accountName}
                  onChange={(e) => setEditing({ ...editing, accountName: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Registered Address
                </label>
                <textarea
                  rows={2}
                  value={editing.registeredAddress}
                  onChange={(e) => setEditing({ ...editing, registeredAddress: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-ink-700 mb-1">GSTIN</label>
                  <input
                    type="text"
                    value={editing.gstNo}
                    onChange={(e) => setEditing({ ...editing, gstNo: e.target.value.toUpperCase() })}
                    placeholder="27AAAAA0000A1Z5"
                    className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-ink-700 mb-1">PAN</label>
                  <input
                    type="text"
                    value={editing.pan}
                    onChange={(e) => setEditing({ ...editing, pan: e.target.value.toUpperCase() })}
                    placeholder="AAAAA0000A"
                    className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Shipping Address (optional)
                </label>
                <input
                  type="text"
                  value={editing.shippingAddress}
                  onChange={(e) => setEditing({ ...editing, shippingAddress: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-ink-700 mb-1">Phone</label>
                  <input
                    type="text"
                    value={editing.phone || ''}
                    onChange={(e) => setEditing({ ...editing, phone: e.target.value })}
                    className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-ink-700 mb-1">Email</label>
                  <input
                    type="email"
                    value={editing.email || ''}
                    onChange={(e) => setEditing({ ...editing, email: e.target.value })}
                    className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                  />
                </div>
              </div>
              <div className="pt-3 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setEditing(null)}
                  className="px-4 py-2 rounded-lg text-xs font-medium border border-paper-300 text-ink-700 hover:bg-paper-100"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="px-4 py-2 rounded-lg text-xs font-semibold bg-ink-900 hover:bg-ink-800 text-white"
                >
                  Save Client
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
