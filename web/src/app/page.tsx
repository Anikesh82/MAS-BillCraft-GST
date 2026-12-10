'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';
import {
  BusinessProfile,
  ClientRef,
  DraftBill,
  InvoiceRecord,
  WebAppState,
} from '@/lib/types';
import {
  buildBillNumber,
  createEmptyDraft,
  isLatestBillInSeries,
  todayISO,
} from '@/lib/billingMath';
import { createDefaultProfile, loadWebAppState, saveWebAppState } from '@/lib/storage';
import { CreateBillView } from '@/components/CreateBillView';
import { DashboardView } from '@/components/DashboardView';
import { HistoryView } from '@/components/HistoryView';
import { ClientsView } from '@/components/ClientsView';
import { ProfileView } from '@/components/ProfileView';
import { MobileAppPromptModal } from '@/components/MobileAppPromptModal';
import {
  Building2,
  FilePlus2,
  History,
  LayoutDashboard,
  Smartphone,
  Users,
} from 'lucide-react';

type TabKey = 'create' | 'dashboard' | 'history' | 'clients' | 'profile';

export default function BillCraftWebWorkspace() {
  const [mounted, setMounted] = useState(false);
  const [activeTab, setActiveTab] = useState<TabKey>('create');
  const [state, setState] = useState<WebAppState>({
    profile: createDefaultProfile(),
    clients: [],
    bills: [],
  });
  const [draft, setDraft] = useState<DraftBill>(() => createEmptyDraft(createDefaultProfile()));
  const [toast, setToast] = useState<string | null>(null);

  useEffect(() => {
    const loaded = loadWebAppState();
    setState(loaded);
    setDraft(createEmptyDraft(loaded.profile));
    setMounted(true);
  }, []);

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => {
      setToast((prev) => (prev === msg ? null : prev));
    }, 3200);
  };

  const commitState = (next: WebAppState) => {
    setState(next);
    saveWebAppState(next);
  };

  const handleSaveProfile = (nextProfile: BusinessProfile) => {
    const nextState: WebAppState = { ...state, profile: nextProfile };
    commitState(nextState);
    setDraft((prev) => ({
      ...prev,
      invoiceNo: prev.viewingHistoryId
        ? prev.invoiceNo
        : buildBillNumber(nextProfile, prev.isNonGst),
      templateId: prev.viewingHistoryId ? prev.templateId : nextProfile.defaultTemplate,
    }));
    setActiveTab('create');
    showToast('Business profile saved locally.');
  };

  const handleImportState = (imported: WebAppState) => {
    commitState(imported);
    setDraft(createEmptyDraft(imported.profile));
    showToast('Backup restored successfully.');
  };

  const handleSaveClient = (client: ClientRef) => {
    const exists = state.clients.some((c) => c.id === client.id);
    const nextClients = exists
      ? state.clients.map((c) => (c.id === client.id ? client : c))
      : [client, ...state.clients];
    commitState({ ...state, clients: nextClients });
    showToast(`Saved client "${client.accountName}".`);
  };

  const handleSaveClientFromDraft = () => {
    const name = draft.ref.accountName.trim();
    if (!name) {
      showToast('Enter a Client Name before saving.');
      return;
    }
    const existing = state.clients.find(
      (c) => c.accountName.trim().toLowerCase() === name.toLowerCase()
    );
    handleSaveClient({
      ...draft.ref,
      id: existing?.id || `cli_${Date.now()}`,
      accountName: name,
    });
  };

  const handleDeleteClient = (clientId: string) => {
    commitState({
      ...state,
      clients: state.clients.filter((c) => c.id !== clientId),
    });
    showToast('Client removed.');
  };

  const handleBillClient = (client: ClientRef) => {
    const next = createEmptyDraft(state.profile);
    next.ref = { ...client };
    setDraft(next);
    setActiveTab('create');
    showToast(`Loaded "${client.accountName}" into a new bill.`);
  };

  const handleIssueAndPrint = () => {
    if (!draft.ref.accountName.trim()) {
      showToast('Please enter a Client / Account Name first.');
      return;
    }
    const hasItems = draft.items.some(
      (i) => i.description.trim() !== '' || (parseFloat(i.amount) || 0) > 0
    );
    if (!hasItems) {
      showToast('Please add at least one line item with an amount.');
      return;
    }

    const isNonGst = Boolean(draft.isNonGst);
    const autoNo = buildBillNumber(state.profile, isNonGst);
    const record: InvoiceRecord = {
      id: draft.viewingHistoryId || `inv_${Date.now()}`,
      invoiceNo: draft.invoiceNo.trim() || autoNo,
      isNonGst,
      date: draft.date || todayISO(),
      dueDate: draft.dueDate,
      status: draft.status,
      currencyCode: draft.currencyCode,
      tax1Label: isNonGst ? '' : draft.tax1Label,
      tax1Rate: isNonGst ? 0 : draft.tax1Rate,
      tax2Label: isNonGst ? '' : draft.tax2Label,
      tax2Rate: isNonGst ? 0 : draft.tax2Rate,
      useDualTax: isNonGst ? false : draft.useDualTax,
      templateId: draft.templateId,
      ref: { ...draft.ref, gstNo: isNonGst ? '' : draft.ref.gstNo },
      items: draft.items.map((i) => ({ ...i })),
      roundOff: draft.roundOff,
      issuedAt: new Date().toISOString(),
    };

    const existingIdx = state.bills.findIndex((b) => b.id === record.id);
    const nextBills =
      existingIdx >= 0
        ? state.bills.map((b) => (b.id === record.id ? record : b))
        : [record, ...state.bills];

    const shouldIncrementSeq =
      existingIdx < 0 && record.invoiceNo.toUpperCase() === autoNo.toUpperCase();
    const nextProfile: BusinessProfile = shouldIncrementSeq
      ? isNonGst
        ? { ...state.profile, nextNonGstSeq: (state.profile.nextNonGstSeq || 1) + 1 }
        : { ...state.profile, nextSeq: (state.profile.nextSeq || 1) + 1 }
      : state.profile;

    commitState({
      ...state,
      profile: nextProfile,
      bills: nextBills,
    });

    showToast(`Issued ${record.invoiceNo}. Opening print / PDF dialog...`);
    window.setTimeout(() => {
      window.print();
    }, 120);
  };

  const handleOpenBill = (bill: InvoiceRecord) => {
    setDraft({
      invoiceNo: bill.invoiceNo,
      isNonGst: Boolean(bill.isNonGst),
      date: bill.date,
      dueDate: bill.dueDate || '',
      status: bill.status,
      currencyCode: bill.currencyCode,
      tax1Label: bill.tax1Label,
      tax1Rate: bill.tax1Rate,
      tax2Label: bill.tax2Label,
      tax2Rate: bill.tax2Rate,
      useDualTax: bill.useDualTax,
      templateId: bill.templateId || 'classic_bordered',
      ref: { ...bill.ref },
      items: bill.items.map((i) => ({ ...i })),
      roundOff: bill.roundOff,
      viewingHistoryId: bill.id,
    });
    setActiveTab('create');
  };

  const handleDuplicateBill = (bill: InvoiceRecord) => {
    const isNonGst = Boolean(bill.isNonGst);
    const nextNo = buildBillNumber(state.profile, isNonGst);
    setDraft({
      invoiceNo: nextNo,
      isNonGst,
      date: todayISO(),
      dueDate: bill.dueDate || '',
      status: 'PENDING',
      currencyCode: bill.currencyCode,
      tax1Label: bill.tax1Label,
      tax1Rate: bill.tax1Rate,
      tax2Label: bill.tax2Label,
      tax2Rate: bill.tax2Rate,
      useDualTax: bill.useDualTax,
      templateId: bill.templateId || state.profile.defaultTemplate,
      ref: { ...bill.ref },
      items: bill.items.map((i, idx) => ({ ...i, id: `dup_${Date.now()}_${idx}` })),
      roundOff: bill.roundOff,
      viewingHistoryId: null,
    });
    setActiveTab('create');
    showToast(`Duplicated into next bill #${nextNo}.`);
  };

  const handleToggleBillStatus = (billId: string) => {
    const nextBills = state.bills.map((b) => {
      if (b.id !== billId) return b;
      const nextStatus: InvoiceRecord['status'] =
        b.status === 'PAID' ? 'PENDING' : b.status === 'VOID' ? 'PENDING' : 'PAID';
      return { ...b, status: nextStatus };
    });
    commitState({ ...state, bills: nextBills });
  };

  const handleVoidBill = (billId: string) => {
    const target = state.bills.find((b) => b.id === billId);
    const nextBills = state.bills.map((b) =>
      b.id === billId ? { ...b, status: 'VOID' as InvoiceRecord['status'] } : b
    );
    commitState({ ...state, bills: nextBills });
    if (draft.viewingHistoryId === billId) {
      setDraft((prev) => ({ ...prev, status: 'VOID' }));
    }
    showToast(
      target ? `Marked ${target.invoiceNo} as Void (excluded from totals).` : 'Marked bill as Void.'
    );
  };

  const handleDeleteBill = (billId: string, reuseNumber: boolean) => {
    const target = state.bills.find((b) => b.id === billId);
    let nextProfile = state.profile;
    let rolledBack = false;

    if (reuseNumber && target && isLatestBillInSeries(target, state.profile)) {
      if (target.isNonGst) {
        nextProfile = {
          ...state.profile,
          nextNonGstSeq: Math.max(1, (state.profile.nextNonGstSeq || 1) - 1),
        };
      } else {
        nextProfile = {
          ...state.profile,
          nextSeq: Math.max(1, (state.profile.nextSeq || 1) - 1),
        };
      }
      rolledBack = true;
    }

    commitState({
      ...state,
      profile: nextProfile,
      bills: state.bills.filter((b) => b.id !== billId),
    });

    if (rolledBack && !draft.viewingHistoryId) {
      setDraft((prev) => ({
        ...prev,
        invoiceNo: buildBillNumber(nextProfile, prev.isNonGst),
      }));
    }

    showToast(
      rolledBack && target
        ? `Deleted ${target.invoiceNo} — number ready to reuse.`
        : 'Bill deleted from history.'
    );
  };

  const navItems: { key: TabKey; label: string; icon: React.ReactNode; badge?: number }[] = [
    { key: 'create', label: 'Create Bill', icon: <FilePlus2 className="w-3.5 h-3.5" /> },
    { key: 'dashboard', label: 'Dashboard', icon: <LayoutDashboard className="w-3.5 h-3.5" /> },
    {
      key: 'history',
      label: 'History',
      icon: <History className="w-3.5 h-3.5" />,
      badge: state.bills.length,
    },
    {
      key: 'clients',
      label: 'Clients',
      icon: <Users className="w-3.5 h-3.5" />,
      badge: state.clients.length,
    },
    { key: 'profile', label: 'Profile', icon: <Building2 className="w-3.5 h-3.5" /> },
  ];

  const nextBillNo = buildBillNumber(state.profile, draft.isNonGst);

  return (
    <div className="min-h-screen flex flex-col">
      {/* Top App Bar */}
      <header className="no-print sticky top-0 z-30 bg-white border-b border-paper-300">
        <div className="max-w-[1520px] mx-auto px-4 sm:px-6 min-h-16 py-2 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-9 h-9 rounded-lg bg-ink-950 text-paper-100 flex items-center justify-center font-mono font-bold text-xs shrink-0">
              MAS
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <h1 className="text-sm sm:text-base font-semibold text-ink-950 truncate">
                  {state.profile.companyName.trim() || 'MAS BillCraft GST'}
                </h1>
                {mounted && (
                  <span className="hidden sm:inline-flex items-center px-2 py-0.5 rounded text-[11px] font-mono font-medium bg-paper-100 text-ink-800 border border-paper-300">
                    Next: {nextBillNo}
                  </span>
                )}
              </div>
              <p className="text-[11px] text-ink-500 truncate">
                Matte Paper Ledger &bull; Local Browser Privacy &bull; A4 Vector PDF Export
              </p>
            </div>
          </div>

          {/* Navigation */}
          <nav className="flex items-center gap-1 bg-paper-100 p-1 rounded-lg border border-paper-300 overflow-x-auto max-w-full">
            {navItems.map((item) => {
              const active = activeTab === item.key;
              return (
                <button
                  key={item.key}
                  type="button"
                  onClick={() => setActiveTab(item.key)}
                  className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium whitespace-nowrap transition ${
                    active
                      ? 'bg-ink-900 text-white'
                      : 'text-ink-600 hover:text-ink-950 hover:bg-paper-200/70'
                  }`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                  {typeof item.badge === 'number' && item.badge > 0 && (
                    <span
                      className={`px-1.5 py-0.2 rounded text-[10px] font-mono font-semibold ${
                        active ? 'bg-ink-700 text-paper-100' : 'bg-paper-200 text-ink-800'
                      }`}
                    >
                      {item.badge}
                    </span>
                  )}
                </button>
              );
            })}
            <Link
              href="/download"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium whitespace-nowrap text-ink-700 hover:text-ink-950 hover:bg-paper-200/70 transition"
            >
              <Smartphone className="w-3.5 h-3.5" />
              <span>Android App</span>
            </Link>
          </nav>
        </div>
      </header>

      {/* Main Content */}
      <main className="flex-1 w-full max-w-[1520px] mx-auto px-4 sm:px-6 py-5">
        {activeTab === 'create' && (
          <CreateBillView
            profile={state.profile}
            draft={draft}
            clients={state.clients}
            onChangeDraft={setDraft}
            onSaveClientFromDraft={handleSaveClientFromDraft}
            onResetDraft={() => {
              setDraft(createEmptyDraft(state.profile));
              showToast('Started a blank invoice.');
            }}
            onIssueAndPrint={handleIssueAndPrint}
            onPrintOnly={() => window.print()}
          />
        )}

        {activeTab === 'dashboard' && (
          <DashboardView
            bills={state.bills}
            defaultCurrency={state.profile.defaultCurrency}
            onCreateNew={() => {
              setDraft(createEmptyDraft(state.profile));
              setActiveTab('create');
            }}
            onOpenBill={handleOpenBill}
          />
        )}

        {activeTab === 'history' && (
          <HistoryView
            profile={state.profile}
            bills={state.bills}
            onOpenBill={handleOpenBill}
            onDuplicateBill={handleDuplicateBill}
            onToggleStatus={handleToggleBillStatus}
            onVoidBill={handleVoidBill}
            onDeleteBill={handleDeleteBill}
          />
        )}

        {activeTab === 'clients' && (
          <ClientsView
            clients={state.clients}
            bills={state.bills}
            defaultCurrency={state.profile.defaultCurrency}
            onSaveClient={handleSaveClient}
            onDeleteClient={handleDeleteClient}
            onBillClient={handleBillClient}
          />
        )}

        {activeTab === 'profile' && (
          <ProfileView
            profile={state.profile}
            fullState={state}
            onSaveProfile={handleSaveProfile}
            onImportState={handleImportState}
          />
        )}
      </main>

      {/* Phone-only Android App Download Prompt */}
      <MobileAppPromptModal />

      {/* Toast Notification */}
      {toast && (
        <div className="no-print fixed bottom-5 right-5 z-50 bg-ink-950 text-paper-100 text-xs font-medium px-4 py-3 rounded-lg shadow-lg border border-ink-800">
          {toast}
        </div>
      )}
    </div>
  );
}
