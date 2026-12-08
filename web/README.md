# MAS BillCraft GST — Next.js Web App

Companion desktop & mobile web application for **MAS BillCraft GST**, styled in a grounded **Matte Charcoal Ink & Warm Paper** palette with 100% browser-local persistence and crisp vector A4 PDF printing.

## Features
- **Exact Classic Bordered GST Default**: Preserves the original bordered A4 GST invoice layout (`classic_bordered`), plus optional **Modern Clean Ledger** and **Minimal Executive** templates selectable per bill or as your default.
- **Full Billing Workspace**: Sequential auto invoice numbering, regional GST/VAT presets (CGST+SGST, IGST, VAT, Zero-Rated), multi-currency formatting, Indian & International Amount in Words, round-off, optional watermark and signature images.
- **Client Directory & History**: Save clients with GSTIN/PAN validation, 1-click invoice autofill, Paid/Pending status toggles, duplicate bills, CSV export, and JSON backup import/export.
- **Revenue Dashboard & Android APK Download**: Monthly volume bar chart and dedicated Android APK download & install guide.

## Run Locally

```bash
cd web
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000). To deploy, point Vercel or any Node/static host at the `web/` directory (`npm run build`).
