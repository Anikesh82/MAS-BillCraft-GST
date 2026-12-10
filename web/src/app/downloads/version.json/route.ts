import { NextRequest, NextResponse } from 'next/server';

export const dynamic = 'force-dynamic';

const RELEASE_META = {
  latestVersionCode: 2,
  latestVersionName: '1.1',
  releaseDate: '2026-12-10',
  apkSizeLabel: '~25 MB',
  releaseNotes: [
    'Non-GST (Without Tax) billing mode across all 3 A4 PDF templates',
    'Independent Non-GST numbering series (BILL-0001) separate from GST invoices',
    'Smart Delete with latest number reuse and GST Void (Cancelled) status',
    'Built-in online update checker (< 1 KB) with optional Update Now / Later popup',
  ],
};

function resolveSafeHost(request: NextRequest): string | null {
  const rawHost = (
    request.headers.get('x-forwarded-host') ||
    request.headers.get('host') ||
    ''
  )
    .split(',')[0]
    .trim();

  // Strict hostname(:port) allowlist to prevent host-header injection
  if (!rawHost || !/^[a-zA-Z0-9.-]+(:\d{1,5})?$/.test(rawHost)) {
    return null;
  }
  return rawHost;
}

export async function GET(request: NextRequest) {
  const host = resolveSafeHost(request);
  const downloadUrl = host
    ? `https://${host}/download`
    : 'https://example.com/download';

  return NextResponse.json(
    {
      ...RELEASE_META,
      downloadUrl,
    },
    {
      status: 200,
      headers: {
        'Cache-Control': 'public, max-age=300',
      },
    }
  );
}
