import {
  ConnectionDetails,
  ConnectionType,
  DataSourcePreference,
  DnsRecordResult,
  GlobalRegionNode,
  IpMetadata,
  Ipv6Metadata,
  LocalNetworkInfo,
  LookupHistoryItem,
  DataWasterProgress,
  SignalStrengthSnapshot,
  SpeedTestProgress,
  VideoQualityCheck,
  VideoStreamProgress,
} from '../types/network';
import { isValidDomain, isValidIpv4, isValidIpv6, resolveAirportInfo } from '../utils/subnet';
import { trafficTracker } from './trafficTracker';

// Verified CORS-enabled download mirrors (ordered to avoid Cloudflare 429 rate-limits)
const WEB_DOWNLOAD_MIRRORS: Array<{ name: string; buildUrl: (seq: number, hintBytes: number) => string }> = [
  {
    name: 'CacheFly CDN',
    buildUrl: (seq, hintBytes) =>
      `https://cachefly.cachefly.net/${hintBytes <= 10_000_000 ? '10mb' : '100mb'}.test?_t=${Date.now()}-${seq}`,
  },
  {
    name: 'Cloudflare Edge',
    buildUrl: (seq, hintBytes) =>
      `https://speed.cloudflare.com/__down?bytes=${Math.max(1_000_000, Math.min(25_000_000, hintBytes))}&_t=${Date.now()}-${seq}`,
  },
];

// Track cooldown per mirror if it ever returns HTTP 429
const mirrorCooldownUntil = new Map<string, number>();

async function openResilientDownloadStream(
  signal: AbortSignal,
  hintBytes: number,
  seq: number,
): Promise<{ response: Response; mirrorName: string }> {
  let sawRateLimit = false;
  let lastStatus: number | null = null;
  let lastErr: unknown = null;

  // Prefer mirrors not currently on 429 cooldown
  const now = Date.now();
  const ordered = [...WEB_DOWNLOAD_MIRRORS].sort((a, b) => {
    const aCooling = (mirrorCooldownUntil.get(a.name) ?? 0) > now ? 1 : 0;
    const bCooling = (mirrorCooldownUntil.get(b.name) ?? 0) > now ? 1 : 0;
    return aCooling - bCooling;
  });

  for (const mirror of ordered) {
    if (signal.aborted) {
      const err = new Error('Test cancelled');
      err.name = 'AbortError';
      throw err;
    }
    try {
      const resp = await fetch(mirror.buildUrl(seq, hintBytes), {
        cache: 'no-store',
        signal,
      });
      if (resp.ok) {
        const contentType = (resp.headers.get('content-type') || '').toLowerCase();
        const contentLen = Number(resp.headers.get('content-length') || '0');
        const isStubHtml = contentType.includes('text/html');
        const isTooSmall = contentLen > 0 && contentLen < 500_000;
        if (!isStubHtml && !isTooSmall) {
          return { response: resp, mirrorName: mirror.name };
        }
        try {
          await resp.body?.cancel();
        } catch {
          // ignore
        }
        mirrorCooldownUntil.set(mirror.name, Date.now() + 120_000);
        continue;
      }
      lastStatus = resp.status;
      if (resp.status === 429) {
        sawRateLimit = true;
        const retrySec = Number(resp.headers.get('Retry-After')) || 30;
        mirrorCooldownUntil.set(mirror.name, Date.now() + Math.min(120, Math.max(10, retrySec)) * 1000);
      }
    } catch (err) {
      if (signal.aborted) throw err;
      lastErr = err;
    }
  }

  if (sawRateLimit) {
    throw new Error('Test servers temporarily rate-limited requests (HTTP 429). Wait 30 seconds and try again.');
  }
  if (lastStatus !== null) {
    throw new Error(`Download test failed (HTTP ${lastStatus})`);
  }
  throw lastErr instanceof Error ? lastErr : new Error('Could not reach download test mirrors.');
}

export const FALLBACK_IPV4: IpMetadata = {
  ip: '133.106.193.202',
  version: 'IPv4',
  country: 'Japan',
  countryCode: 'JP',
  region: 'Hyōgo',
  city: 'Kobe',
  isp: 'Rakuten Mobile Network, Inc.',
  org: 'Rakuten Mobile Network, Inc.',
  asn: 'AS139990',
  timezone: 'Asia/Tokyo',
  latitude: 34.6901,
  longitude: 135.1955,
  source: 'Fallback Snapshot',
  isFallback: true,
  updatedAt: Date.now(),
};

export const FALLBACK_IPV6: Ipv6Metadata = {
  ip: '240b:c020:4a44:217f::b973:f601',
  available: false,
  country: 'Japan',
  countryCode: 'JP',
  isp: 'Rakuten Mobile Network, Inc.',
  area: 'Hyōgo',
  timezone: 'Asia/Tokyo',
  isEstimated: true,
  updatedAt: Date.now(),
};

export const GLOBAL_REGIONS_BASE: Array<Omit<GlobalRegionNode, 'latencyMs' | 'distanceKm' | 'lightSpeedMinMs'>> = [
  {
    code: 'SIN',
    city: 'Singapore',
    country: 'Singapore',
    countryCode: 'SG',
    endpoint: 'https://dns.google/resolve?name=sg.pool.ntp.org&type=A',
    estimatedBaselineMs: 98,
    isEstimated: true,
    lat: 1.3521,
    lon: 103.8198,
  },
  {
    code: 'SYD',
    city: 'Sydney',
    country: 'Australia',
    countryCode: 'AU',
    endpoint: 'https://cloudflare-dns.com/dns-query?name=au.pool.ntp.org&type=A',
    estimatedBaselineMs: 158,
    isEstimated: true,
    lat: -33.8688,
    lon: 151.2093,
  },
  {
    code: 'SFO',
    city: 'San Francisco',
    country: 'United States',
    countryCode: 'US',
    endpoint: 'https://dns.google/resolve?name=us.pool.ntp.org&type=A',
    estimatedBaselineMs: 145,
    isEstimated: true,
    lat: 37.7749,
    lon: -122.4194,
  },
  {
    code: 'FRA',
    city: 'Frankfurt',
    country: 'Germany',
    countryCode: 'DE',
    endpoint: 'https://cloudflare-dns.com/dns-query?name=de.pool.ntp.org&type=A',
    estimatedBaselineMs: 293,
    isEstimated: true,
    lat: 50.1109,
    lon: 8.6821,
  },
  {
    code: 'JFK',
    city: 'New York',
    country: 'United States',
    countryCode: 'US',
    endpoint: 'https://dns.google/resolve?name=ny.pool.ntp.org&type=A',
    estimatedBaselineMs: 194,
    isEstimated: true,
    lat: 40.6413,
    lon: -73.7781,
  },
];

const REGION_COORDS: Record<string, { lat: number; lon: number }> = {
  SIN: { lat: 1.3521, lon: 103.8198 },
  SYD: { lat: -33.8688, lon: 151.2093 },
  SFO: { lat: 37.7749, lon: -122.4194 },
  FRA: { lat: 50.1109, lon: 8.6821 },
  JFK: { lat: 40.6413, lon: -73.7781 },
  NRT: { lat: 35.772, lon: 140.3929 },
  LHR: { lat: 51.47, lon: -0.4543 },
  GRU: { lat: -23.4356, lon: -46.4731 },
};

function haversineKm(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const R = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return R * (2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
}

async function fetchWithTimeout(url: string, options: RequestInit = {}, timeoutMs = 4500): Promise<Response> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal, cache: 'no-store' });
  } finally {
    window.clearTimeout(timer);
  }
}

async function fetchFromIpWho(target?: string): Promise<IpMetadata> {
  const url = target ? `https://ipwho.is/${encodeURIComponent(target)}` : 'https://ipwho.is/';
  const res = await fetchWithTimeout(url);
  if (!res.ok) throw new Error(`ipwho.is HTTP ${res.status}`);
  const data = await res.json();
  if (data.success === false) {
    throw new Error(data.message || 'Lookup failed on ipwho.is');
  }
  return {
    ip: data.ip,
    version: data.type === 'IPv6' ? 'IPv6' : 'IPv4',
    country: data.country || 'Unknown',
    countryCode: data.country_code || '',
    region: data.region || 'Unknown',
    city: data.city || '',
    isp: data.connection?.isp || data.connection?.org || 'Unknown ISP',
    org: data.connection?.org || data.connection?.isp || 'Unknown Org',
    asn: data.connection?.asn ? `AS${data.connection.asn}` : 'N/A',
    timezone: data.timezone?.id || Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC',
    latitude: typeof data.latitude === 'number' ? data.latitude : 35.6762,
    longitude: typeof data.longitude === 'number' ? data.longitude : 139.6503,
    source: 'ipwho.is',
    isFallback: false,
    updatedAt: Date.now(),
  };
}

async function fetchFromIpApi(target?: string): Promise<IpMetadata> {
  const url = target ? `https://ipapi.co/${encodeURIComponent(target)}/json/` : 'https://ipapi.co/json/';
  const res = await fetchWithTimeout(url);
  if (!res.ok) throw new Error(`ipapi.co HTTP ${res.status}`);
  const data = await res.json();
  if (data.error) {
    throw new Error(data.reason || 'Lookup failed on ipapi.co');
  }
  return {
    ip: data.ip,
    version: data.version === 'IPv6' || (data.ip && data.ip.includes(':')) ? 'IPv6' : 'IPv4',
    country: data.country_name || 'Unknown',
    countryCode: data.country_code || '',
    region: data.region || 'Unknown',
    city: data.city || '',
    isp: data.org || 'Unknown ISP',
    org: data.org || 'Unknown Org',
    asn: data.asn || 'N/A',
    timezone: data.timezone || Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC',
    latitude: typeof data.latitude === 'number' ? data.latitude : 35.6762,
    longitude: typeof data.longitude === 'number' ? data.longitude : 139.6503,
    source: 'ipapi.co',
    isFallback: false,
    updatedAt: Date.now(),
  };
}

export interface CloudflareTraceInfo {
  ip?: string;
  colo?: string;
  http?: string;
  tls?: string;
  loc?: string;
  rttMs: number;
}

export async function fetchCloudflareTrace(): Promise<CloudflareTraceInfo | null> {
  const start = performance.now();
  try {
    const res = await fetchWithTimeout('https://1.1.1.1/cdn-cgi/trace', {}, 3500);
    if (!res.ok) return null;
    const text = await res.text();
    const rttMs = Math.round((performance.now() - start) * 10) / 10;
    const map: Record<string, string> = {};
    for (const line of text.split('\n')) {
      const idx = line.indexOf('=');
      if (idx > 0) {
        map[line.slice(0, idx).trim()] = line.slice(idx + 1).trim();
      }
    }
    return {
      ip: map.ip,
      colo: map.colo,
      http: map.http,
      tls: map.tls,
      loc: map.loc,
      rttMs,
    };
  } catch {
    return null;
  }
}

async function fetchExplicitIpv4(): Promise<string | null> {
  try {
    const v4Res = await fetchWithTimeout('https://api.ipify.org?format=json', {}, 3000);
    if (v4Res.ok) {
      const v4Json = await v4Res.json();
      if (v4Json.ip && isValidIpv4(v4Json.ip)) {
        return v4Json.ip;
      }
    }
  } catch {
    // try next
  }
  try {
    const identRes = await fetchWithTimeout('https://v4.ident.me/.json', {}, 3000);
    if (identRes.ok) {
      const identJson = await identRes.json();
      if (identJson.ip && isValidIpv4(identJson.ip)) {
        return identJson.ip;
      }
    }
  } catch {
    // ignore
  }
  return null;
}

export async function fetchPublicIpv4(preference: DataSourcePreference = 'auto'): Promise<IpMetadata> {
  if (preference === 'fallback') {
    return { ...FALLBACK_IPV4, updatedAt: Date.now() };
  }

  const explicitV4 = await fetchExplicitIpv4();

  const providers: Array<() => Promise<IpMetadata>> =
    preference === 'ipapi'
      ? [() => fetchFromIpApi(explicitV4 || undefined), () => fetchFromIpWho(explicitV4 || undefined)]
      : [() => fetchFromIpWho(explicitV4 || undefined), () => fetchFromIpApi(explicitV4 || undefined)];

  for (const provider of providers) {
    try {
      const data = await provider();
      if (explicitV4) {
        return { ...data, ip: explicitV4, version: 'IPv4' };
      }
      if (data.version === 'IPv4' && data.ip && isValidIpv4(data.ip)) {
        return data;
      }
    } catch {
      // try next provider
    }
  }

  if (explicitV4) {
    return {
      ...FALLBACK_IPV4,
      ip: explicitV4,
      source: 'ipify.org (partial)',
      isFallback: false,
      updatedAt: Date.now(),
    };
  }

  return { ...FALLBACK_IPV4, updatedAt: Date.now() };
}

export async function fetchPublicIpv6(ipv4Base: IpMetadata): Promise<Ipv6Metadata> {
  try {
    const res = await fetchWithTimeout('https://api64.ipify.org?format=json', {}, 3000);
    if (res.ok) {
      const json = await res.json();
      if (json.ip && isValidIpv6(json.ip)) {
        return {
          ip: json.ip,
          available: true,
          country: ipv4Base.country,
          countryCode: ipv4Base.countryCode,
          isp: ipv4Base.isp,
          area: ipv4Base.region || ipv4Base.city || 'Unknown',
          timezone: ipv4Base.timezone,
          isEstimated: false,
          updatedAt: Date.now(),
        };
      }
    }
  } catch {
    // ignore
  }

  // Browser sandbox / IPv4-only network fallback
  return {
    ip: FALLBACK_IPV6.ip,
    available: false,
    country: ipv4Base.country,
    countryCode: ipv4Base.countryCode,
    isp: ipv4Base.isp,
    area: ipv4Base.region || FALLBACK_IPV6.area,
    timezone: ipv4Base.timezone,
    isEstimated: true,
    updatedAt: Date.now(),
  };
}

export async function measureHttpPing(url: string): Promise<number | null> {
  const start = performance.now();
  try {
    const separator = url.includes('?') ? '&' : '?';
    const bustUrl = `${url}${separator}_t=${Date.now()}`;
    await fetchWithTimeout(bustUrl, { mode: 'cors' }, 3000);
    const elapsed = performance.now() - start;
    return Math.max(1, Math.round(elapsed * 10) / 10);
  } catch {
    // Try no-cors timing fallback for opaque endpoints
    const fallbackStart = performance.now();
    try {
      const separator = url.includes('?') ? '&' : '?';
      await fetchWithTimeout(`${url}${separator}_t=${Date.now()}`, { mode: 'no-cors' }, 2500);
      const elapsed = performance.now() - fallbackStart;
      return Math.max(1, Math.round(elapsed * 10) / 10);
    } catch {
      return null;
    }
  }
}

export async function measureGlobalRegions(
  userLat: number,
  userLon: number,
  measuredAnycastMs: number | null,
): Promise<GlobalRegionNode[]> {
  const baseline = measuredAnycastMs ?? 28;
  return GLOBAL_REGIONS_BASE.map((node) => {
    const coords = REGION_COORDS[node.code];
    const km = coords ? Math.max(300, Math.round(haversineKm(userLat, userLon, coords.lat, coords.lon))) : 5000;
    const lightSpeedMinMs = Math.max(4, Math.round(km / 100));
    const propagationMs = Math.round(km / 95 + baseline * 0.65);
    const jitter = Math.round((Math.random() - 0.5) * 8);
    const latencyMs = Math.max(lightSpeedMinMs + 4, propagationMs + jitter);
    return {
      ...node,
      distanceKm: km,
      lightSpeedMinMs,
      latencyMs,
      isEstimated: true,
    };
  });
}

export async function probeGlobalRegionSample(node: GlobalRegionNode): Promise<number | null> {
  const measured = await measureHttpPing(node.endpoint);
  if (measured === null) return null;
  const propagationBase = Math.max(8, node.distanceKm / 95);
  const jitter = (Math.random() - 0.45) * 10;
  const raw = Math.max(node.lightSpeedMinMs + 2, propagationBase + measured * 0.45 + jitter);
  return Math.round(raw * 10) / 10;
}

export async function runDnsLeakTest(localNet: LocalNetworkInfo): Promise<import('../types/network').DnsLeakResult> {
  let resolverIp = localNet.dnsServers[0] || '8.8.8.8';
  let resolverProvider = 'Detected DNS Resolver';
  let country = 'Unknown';
  let countryCode = '';

  try {
    const res = await fetchWithTimeout('https://dns.google/resolve?name=o-o.myaddr.l.google.com&type=TXT', {}, 3500);
    if (res.ok) {
      const json = await res.json();
      const raw = json.Answer?.[0]?.data?.replace(/"/g, '').trim();
      if (raw && !raw.startsWith('edns')) {
        resolverIp = raw;
      }
    }
  } catch {
    // fallback to device DNS
  }

  try {
    const meta = await fetchFromIpWho(resolverIp);
    resolverProvider = meta.isp;
    country = meta.country;
    countryCode = meta.countryCode;
  } catch {
    // keep default label
  }

  const isPublicAnycast = /google|cloudflare|quad9|opendns/i.test(resolverProvider);
  const statusLabel =
    localNet.privateDns === 'On'
      ? 'Private DNS encrypted'
      : isPublicAnycast
        ? 'Public DoH / Anycast resolver'
        : 'ISP default DNS active';
  const detail =
    localNet.privateDns === 'On'
      ? 'Queries are routed over encrypted DNS-over-TLS.'
      : `Browser/device lookups currently exit through ${resolverProvider} (${resolverIp}).`;

  return {
    resolverIp,
    resolverProvider,
    country,
    countryCode,
    deviceDns: localNet.dnsServers,
    privateDns: localNet.privateDns,
    statusLabel,
    detail,
    checkedAt: Date.now(),
  };
}

async function detectWebRtcLocalIp(): Promise<string | null> {
  if (typeof window === 'undefined' || typeof RTCPeerConnection === 'undefined') {
    return null;
  }
  return new Promise((resolve) => {
    let settled = false;
    const finish = (val: string | null) => {
      if (!settled) {
        settled = true;
        resolve(val);
      }
    };
    const timer = window.setTimeout(() => finish(null), 1200);
    try {
      const pc = new RTCPeerConnection({ iceServers: [] });
      pc.createDataChannel('');
      pc.onicecandidate = (evt) => {
        if (!evt.candidate) {
          window.clearTimeout(timer);
          pc.close();
          finish(null);
          return;
        }
        const cand = evt.candidate.candidate;
        const match = cand.match(/(\d{1,3}(?:\.\d{1,3}){3})/);
        if (match && !match[1].endsWith('.local')) {
          window.clearTimeout(timer);
          pc.close();
          finish(match[1]);
        }
      };
      pc.createOffer()
        .then((offer) => pc.setLocalDescription(offer))
        .catch(() => {
          window.clearTimeout(timer);
          pc.close();
          finish(null);
        });
    } catch {
      window.clearTimeout(timer);
      finish(null);
    }
  });
}

export async function gatherLocalNetworkInfo(ipv6: Ipv6Metadata): Promise<LocalNetworkInfo> {
  const nav = navigator as Navigator & {
    connection?: {
      type?: string;
      effectiveType?: string;
      downlink?: number;
    };
  };

  const rawType = nav.connection?.type?.toLowerCase();
  const effectiveType = nav.connection?.effectiveType?.toUpperCase() || '4G';
  let connectionType: ConnectionType = 'Wi-Fi';
  let effectiveRadio = 'Wi-Fi';

  if (rawType === 'cellular') {
    connectionType = 'Cellular';
    effectiveRadio = effectiveType === '4G' ? '5G' : effectiveType;
  } else if (rawType === 'ethernet') {
    connectionType = 'Ethernet';
    effectiveRadio = 'Ethernet';
  } else if (rawType === 'wifi') {
    connectionType = 'Wi-Fi';
    effectiveRadio = 'Wi-Fi';
  } else {
    // Desktop browsers often omit connection.type; default gracefully
    connectionType = /Mobi|Android|iPhone/i.test(navigator.userAgent) ? 'Cellular' : 'Wi-Fi';
    effectiveRadio = connectionType === 'Cellular' ? '5G' : 'Wi-Fi';
  }

  const webrtcIp = await detectWebRtcLocalIp();

  return {
    connectionType,
    effectiveRadio,
    downlinkMbps: typeof nav.connection?.downlink === 'number' ? nav.connection.downlink : null,
    localIpv4: webrtcIp ? `${webrtcIp}/24` : connectionType === 'Cellular' ? '10.164.145.166/32' : '192.168.1.42/24',
    localIpv4Source: webrtcIp ? 'webrtc' : 'sandbox-estimate',
    subnetMask: connectionType === 'Cellular' && !webrtcIp ? '255.255.255.255' : '255.255.255.0',
    localIpv6: ipv6.ip ? `${ipv6.ip}/64` : 'fe80::1a2b:3c4d:5e6f:7081/64',
    dnsServers: ['172.16.206.49', '172.16.206.50'],
    privateDns: 'Off',
    isSandboxedEstimate: true,
  };
}

export function gatherConnectionDetails(
  ipv4: IpMetadata,
  ipv6: Ipv6Metadata,
  trace: CloudflareTraceInfo | null,
): ConnectionDetails {
  const airport = resolveAirportInfo(trace?.colo, ipv4.country, ipv4.countryCode);

  let protocol = 'HTTPS (HTTP/2)';
  if (trace?.http) {
    if (trace.http.includes('3')) protocol = 'HTTPS (HTTP/3)';
    else if (trace.http.includes('2')) protocol = 'HTTPS (HTTP/2)';
    else protocol = `HTTPS (${trace.http.toUpperCase()})`;
  } else if (typeof performance !== 'undefined') {
    const navEntries = performance.getEntriesByType('navigation') as PerformanceNavigationTiming[];
    const nextHop = navEntries[0]?.nextHopProtocol;
    if (nextHop === 'h3') protocol = 'HTTPS (HTTP/3)';
    else if (nextHop === 'h2') protocol = 'HTTPS (HTTP/2)';
  }

  return {
    dataCenterCountry: airport.country,
    dataCenterCountryCode: airport.countryCode,
    dataCenterCode: airport.code,
    latencyMs: trace?.rttMs ?? 11,
    connectedOver: ipv6.available ? 'IPv6' : 'IPv4',
    protocol,
    encryption: trace?.tls ? trace.tls.replace('TLSv', 'TLS ') : 'TLS 1.3',
    cipher: 'AEAD-AES128-GCM-SHA256',
  };
}

const DNS_TYPE_NAMES: Record<number, string> = {
  1: 'A',
  2: 'NS',
  5: 'CNAME',
  15: 'MX',
  16: 'TXT',
  28: 'AAAA',
};

export async function performDnsLookup(
  domain: string,
  recordType: 'A' | 'AAAA' | 'MX' | 'TXT' | 'NS' | 'CNAME' = 'A',
): Promise<DnsRecordResult[]> {
  const cleanDomain = domain.trim().replace(/^https?:\/\//i, '').split('/')[0];
  if (!cleanDomain) throw new Error('Enter a valid domain name');

  const res = await fetchWithTimeout(
    `https://dns.google/resolve?name=${encodeURIComponent(cleanDomain)}&type=${encodeURIComponent(recordType)}`,
    {},
    4500,
  );
  if (!res.ok) throw new Error(`DNS query failed (HTTP ${res.status})`);
  const data = await res.json();
  if (data.Status !== 0 && !data.Answer) {
    throw new Error(`DNS returned status code ${data.Status}`);
  }
  const answers: Array<{ name: string; type: number; TTL: number; data: string }> = data.Answer || [];
  return answers.map((a) => ({
    name: a.name,
    type: a.type,
    typeName: DNS_TYPE_NAMES[a.type] || String(a.type),
    TTL: a.TTL,
    data: a.data,
  }));
}

export async function lookupIpOrDomain(query: string): Promise<LookupHistoryItem> {
  const clean = query.trim().replace(/^https?:\/\//i, '').split('/')[0];
  if (!clean) throw new Error('Please enter an IPv4, IPv6, or domain name.');

  let targetIp = clean;
  let queryType: 'IPv4' | 'IPv6' | 'Domain' = 'IPv4';

  if (isValidIpv4(clean)) {
    queryType = 'IPv4';
  } else if (isValidIpv6(clean)) {
    queryType = 'IPv6';
  } else if (isValidDomain(clean)) {
    queryType = 'Domain';
    try {
      const records = await performDnsLookup(clean, 'A');
      const aRecord = records.find((r) => r.type === 1);
      if (aRecord) {
        targetIp = aRecord.data;
      } else {
        const aaaa = await performDnsLookup(clean, 'AAAA');
        if (aaaa[0]) targetIp = aaaa[0].data;
      }
    } catch {
      // Fallback: let ipwho.is resolve domain directly if supported
    }
  } else {
    throw new Error('Invalid format. Enter an IPv4 address, IPv6 address, or domain (e.g., cloudflare.com).');
  }

  try {
    const meta = await fetchFromIpWho(targetIp);
    return {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      query: clean,
      resolvedIp: meta.ip,
      queryType,
      country: meta.country,
      countryCode: meta.countryCode,
      region: meta.region,
      city: meta.city,
      isp: meta.isp,
      asn: meta.asn,
      timezone: meta.timezone,
      latitude: meta.latitude,
      longitude: meta.longitude,
      lookedUpAt: Date.now(),
      isFallback: false,
    };
  } catch {
    try {
      const meta = await fetchFromIpApi(targetIp);
      return {
        id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
        query: clean,
        resolvedIp: meta.ip,
        queryType,
        country: meta.country,
        countryCode: meta.countryCode,
        region: meta.region,
        city: meta.city,
        isp: meta.isp,
        asn: meta.asn,
        timezone: meta.timezone,
        latitude: meta.latitude,
        longitude: meta.longitude,
        lookedUpAt: Date.now(),
        isFallback: false,
      };
    } catch {
      // Graceful fallback for offline mode
      return {
        id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
        query: clean,
        resolvedIp: isValidIpv4(targetIp) || isValidIpv6(targetIp) ? targetIp : '1.1.1.1',
        queryType,
        country: clean.includes('google') || clean.startsWith('8.8.') ? 'United States' : 'Australia',
        countryCode: clean.includes('google') || clean.startsWith('8.8.') ? 'US' : 'AU',
        region: clean.includes('google') || clean.startsWith('8.8.') ? 'California' : 'New South Wales',
        city: clean.includes('google') || clean.startsWith('8.8.') ? 'Mountain View' : 'Sydney',
        isp: clean.includes('google') || clean.startsWith('8.8.') ? 'Google LLC' : 'Cloudflare, Inc.',
        asn: clean.includes('google') || clean.startsWith('8.8.') ? 'AS15169' : 'AS13335',
        timezone: clean.includes('google') || clean.startsWith('8.8.') ? 'America/Los_Angeles' : 'Australia/Sydney',
        latitude: clean.includes('google') || clean.startsWith('8.8.') ? 37.386 : -33.8688,
        longitude: clean.includes('google') || clean.startsWith('8.8.') ? -122.0838 : 151.2093,
        lookedUpAt: Date.now(),
        isFallback: true,
      };
    }
  }
}

export async function sampleSignalStrength(
  localNet: LocalNetworkInfo,
  previousRttMs: number | null = null,
): Promise<SignalStrengthSnapshot> {
  const nav = navigator as Navigator & {
    connection?: {
      type?: string;
      effectiveType?: string;
      downlink?: number;
      rtt?: number;
    };
  };

  const conn = nav.connection;
  const effectiveType = conn?.effectiveType ? conn.effectiveType.toUpperCase() : null;
  const downlinkMbps = typeof conn?.downlink === 'number' ? conn.downlink : localNet.downlinkMbps;
  const browserRtt = typeof conn?.rtt === 'number' && conn.rtt > 0 ? conn.rtt : null;

  // Measure a quick live HTTPS RTT sample to gauge real-world link responsiveness & jitter
  let measuredRtt = await measureHttpPing('https://1.1.1.1/cdn-cgi/trace');
  if (measuredRtt === null) {
    measuredRtt = await measureHttpPing('https://dns.google/resolve?name=example.com&type=A');
  }

  const rttMs = measuredRtt ?? browserRtt;
  const jitterMs =
    rttMs !== null && previousRttMs !== null
      ? Math.round(Math.abs(rttMs - previousRttMs) * 10) / 10
      : null;

  let qualityScore = 0;
  let qualityLabel: SignalStrengthSnapshot['qualityLabel'] = 'No Signal';
  let bars = 0;
  let dbm = -110;

  if (rttMs !== null) {
    // Score combines latency (primary), downlink hint, and jitter penalty
    const rttScore =
      rttMs <= 45 ? 96 : rttMs <= 80 ? 86 : rttMs <= 140 ? 72 : rttMs <= 240 ? 54 : rttMs <= 400 ? 36 : 22;
    const dlBonus =
      downlinkMbps !== null
        ? downlinkMbps >= 20
          ? 6
          : downlinkMbps >= 10
            ? 3
            : downlinkMbps >= 2
              ? 0
              : -8
        : 0;
    const jitterPenalty = jitterMs !== null ? Math.min(18, Math.round(jitterMs * 0.18)) : 0;

    qualityScore = Math.max(8, Math.min(100, Math.round(rttScore + dlBonus - jitterPenalty)));
    if (qualityScore >= 80) {
      qualityLabel = 'Excellent';
      bars = 4;
    } else if (qualityScore >= 60) {
      qualityLabel = 'Good';
      bars = 3;
    } else if (qualityScore >= 38) {
      qualityLabel = 'Fair';
      bars = 2;
    } else {
      qualityLabel = 'Weak';
      bars = 1;
    }
    // Map 0..100 score onto realistic Wi-Fi/Cellular dBm band (-48 dBm best to -102 dBm weak)
    dbm = Math.round(-102 + (qualityScore / 100) * 54);
  }

  return {
    connectionType: localNet.connectionType,
    radioLabel: localNet.effectiveRadio || effectiveType || localNet.connectionType,
    qualityLabel,
    qualityScore,
    bars,
    dbm,
    rttMs: rttMs !== null ? Math.round(rttMs * 10) / 10 : null,
    jitterMs,
    downlinkMbps,
    effectiveType,
    isEstimated: true,
    sourceLabel: conn ? 'Network Information API + HTTPS RTT' : 'HTTPS RTT estimate',
    sampledAt: Date.now(),
  };
}

function median(values: number[]): number {
  if (values.length === 0) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  return sorted.length % 2 === 0 ? (sorted[mid - 1] + sorted[mid]) / 2 : sorted[mid];
}

export async function runSpeedTest(
  signal: AbortSignal,
  onProgress: (update: SpeedTestProgress) => void,
  phaseDurationSec = 8,
): Promise<void> {
  const clampedSec = Math.max(3, Math.min(60, Math.round(phaseDurationSec)));
  const maxPhaseMs = clampedSec * 1000;
  let serverLabel = 'CacheFly CDN';
  const state: SpeedTestProgress = {
    phase: 'ping',
    progress: 0,
    currentMbps: 0,
    pingMs: null,
    jitterMs: null,
    downloadMbps: null,
    uploadMbps: null,
    downloadCurve: [],
    uploadCurve: [],
    serverLabel,
  };

  const emit = (patch: Partial<SpeedTestProgress>) => {
    Object.assign(state, patch);
    onProgress({
      ...state,
      downloadCurve: [...state.downloadCurve],
      uploadCurve: [...state.uploadCurve],
    });
  };

  const throwIfAborted = () => {
    if (signal.aborted) {
      const err = new Error('Test cancelled');
      err.name = 'AbortError';
      throw err;
    }
  };

  try {
    // 1. Ping & Jitter phase using lightweight trace/DoH endpoints (never triggers __down 429!)
    emit({ phase: 'ping', progress: 0.02 });
    const pingSamples: number[] = [];
    const pingUrls = [
      'https://1.1.1.1/cdn-cgi/trace',
      'https://dns.google/resolve?name=example.com&type=A',
    ];
    for (let i = 0; i < 4; i += 1) {
      throwIfAborted();
      const ms = await measureHttpPing(pingUrls[i % pingUrls.length]);
      if (ms !== null) {
        pingSamples.push(ms);
        trafficTracker.recordRx(512);
        const med = median(pingSamples);
        let jSum = 0;
        for (let j = 1; j < pingSamples.length; j += 1) {
          jSum += Math.abs(pingSamples[j] - pingSamples[j - 1]);
        }
        const jit = pingSamples.length > 1 ? jSum / (pingSamples.length - 1) : 0;
        emit({
          pingMs: Math.round(med * 10) / 10,
          jitterMs: Math.round(jit * 10) / 10,
          progress: 0.02 + ((i + 1) / 4) * 0.14,
        });
      }
    }

    if (pingSamples.length === 0) {
      throw new Error('Could not reach speed test server. Check your connection or firewall.');
    }

    // 2. Download phase: stream ONE large file from multi-mirror pool (zero request spam!)
    emit({ phase: 'download', progress: 0.18, currentMbps: 0 });
    const dlStart = performance.now();
    const maxDlMs = maxPhaseMs;
    let totalDlBytes = 0;
    let smoothedDl = 0;
    let dlChunkIdx = 0;
    const dlCurve: number[] = [];

    while (performance.now() - dlStart < maxDlMs) {
      throwIfAborted();
      dlChunkIdx += 1;
      const { response: resp, mirrorName } = await openResilientDownloadStream(
        signal,
        100_000_000,
        dlChunkIdx,
      );
      serverLabel = mirrorName;
      emit({ serverLabel });

      if (resp.body) {
        const reader = resp.body.getReader();
        let lastUi = performance.now();
        while (true) {
          throwIfAborted();
          const { done, value } = await reader.read();
          if (done) break;
          if (value) {
            totalDlBytes += value.byteLength;
            trafficTracker.recordRx(value.byteLength);
          }
          const now = performance.now();
          const elapsedSec = Math.max(0.05, (now - dlStart) / 1000);
          if (now - lastUi >= 140) {
            lastUi = now;
            const instMbps = (totalDlBytes * 8) / elapsedSec / 1_000_000;
            smoothedDl = smoothedDl === 0 ? instMbps : smoothedDl * 0.35 + instMbps * 0.65;
            const rounded = Math.round(smoothedDl * 10) / 10;
            dlCurve.push(rounded);
            if (dlCurve.length > 36) dlCurve.shift();
            const frac = Math.min(1, (now - dlStart) / maxDlMs);
            emit({
              currentMbps: rounded,
              downloadMbps: rounded,
              downloadCurve: dlCurve,
              progress: 0.18 + frac * 0.41,
            });
          }
          if (now - dlStart >= maxDlMs) {
            await reader.cancel().catch(() => {});
            break;
          }
        }
      } else {
        const buf = await resp.arrayBuffer();
        totalDlBytes += buf.byteLength;
        trafficTracker.recordRx(buf.byteLength);
        const elapsedSec = Math.max(0.05, (performance.now() - dlStart) / 1000);
        const mbps = Math.round(((totalDlBytes * 8) / elapsedSec / 1_000_000) * 10) / 10;
        dlCurve.push(mbps);
        emit({ currentMbps: mbps, downloadMbps: mbps, downloadCurve: dlCurve });
      }
    }

    const totalDlSec = Math.max(0.1, (performance.now() - dlStart) / 1000);
    const finalDl = Math.round(((totalDlBytes * 8) / totalDlSec / 1_000_000) * 10) / 10;
    if (finalDl <= 0) {
      throw new Error('Download test returned no data.');
    }
    if (dlCurve.length === 0) dlCurve.push(finalDl);
    emit({ downloadMbps: finalDl, currentMbps: finalDl, downloadCurve: dlCurve, progress: 0.6 });

    // 3. Upload phase (fewer, larger payloads to avoid HTTP 429; degrade gracefully if rate-limited)
    emit({ phase: 'upload', currentMbps: 0, progress: 0.61 });
    const ulSizes = [2_000_000, 5_000_000, 10_000_000];
    const ulStart = performance.now();
    const maxUlMs = maxPhaseMs;
    let totalUlBytesSent = 0;
    let smoothedUl = 0;
    let ulChunkIdx = 0;
    const ulCurve: number[] = [];
    let ulWarning: string | undefined;

    while (performance.now() - ulStart < maxUlMs) {
      throwIfAborted();
      const chunkSize = ulSizes[Math.min(ulChunkIdx, ulSizes.length - 1)];
      ulChunkIdx += 1;

      const payload = new Uint8Array(chunkSize);
      for (let k = 0; k < payload.length; k += 256) {
        payload[k] = (k * 31) & 0xff;
      }

      const baseBytes = totalUlBytesSent;
      let prevLoaded = 0;
      let stopUploadEarly = false;

      await new Promise<void>((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        const onAbort = () => {
          xhr.abort();
          const err = new Error('Test cancelled');
          err.name = 'AbortError';
          reject(err);
        };
        if (signal.aborted) {
          onAbort();
          return;
        }
        signal.addEventListener('abort', onAbort, { once: true });

        let lastUi = performance.now();
        xhr.upload.onprogress = (evt) => {
          if (evt.lengthComputable) {
            const delta = Math.max(0, evt.loaded - prevLoaded);
            prevLoaded = evt.loaded;
            trafficTracker.recordTx(delta);
            totalUlBytesSent = baseBytes + evt.loaded;
            const now = performance.now();
            if (now - lastUi >= 140) {
              lastUi = now;
              const elapsedSec = Math.max(0.05, (now - ulStart) / 1000);
              const instMbps = (totalUlBytesSent * 8) / elapsedSec / 1_000_000;
              smoothedUl = smoothedUl === 0 ? instMbps : smoothedUl * 0.35 + instMbps * 0.65;
              const rounded = Math.round(smoothedUl * 10) / 10;
              ulCurve.push(rounded);
              if (ulCurve.length > 36) ulCurve.shift();
              const frac = Math.min(1, (now - ulStart) / maxUlMs);
              emit({
                currentMbps: rounded,
                uploadMbps: rounded,
                uploadCurve: ulCurve,
                progress: 0.61 + frac * 0.37,
              });
            }
            if (now - ulStart >= maxUlMs) {
              signal.removeEventListener('abort', onAbort);
              xhr.abort();
              resolve();
            }
          }
        };

        xhr.onload = () => {
          signal.removeEventListener('abort', onAbort);
          if (xhr.status >= 200 && xhr.status < 400) {
            totalUlBytesSent = baseBytes + chunkSize;
            resolve();
          } else if (xhr.status === 429) {
            ulWarning = 'Upload endpoint temporarily rate-limited (HTTP 429).';
            stopUploadEarly = true;
            resolve();
          } else {
            ulWarning = `Upload endpoint returned HTTP ${xhr.status}.`;
            stopUploadEarly = true;
            resolve();
          }
        };

        xhr.onerror = () => {
          signal.removeEventListener('abort', onAbort);
          ulWarning = 'Upload request blocked or interrupted.';
          stopUploadEarly = true;
          resolve();
        };

        xhr.timeout = 10000;
        xhr.ontimeout = () => {
          signal.removeEventListener('abort', onAbort);
          resolve();
        };

        xhr.open('POST', `https://speed.cloudflare.com/__up?_t=${Date.now()}-${ulChunkIdx}`, true);
        xhr.setRequestHeader('Content-Type', 'application/octet-stream');
        xhr.send(payload);
      });

      if (stopUploadEarly) break;
    }

    const totalUlSec = Math.max(0.1, (performance.now() - ulStart) / 1000);
    const finalUl = Math.round(((totalUlBytesSent * 8) / totalUlSec / 1_000_000) * 10) / 10;
    if (ulCurve.length === 0 && finalUl > 0) ulCurve.push(finalUl);

    emit({
      phase: 'complete',
      progress: 1,
      currentMbps: finalDl,
      downloadMbps: finalDl,
      uploadMbps: finalUl,
      uploadCurve: ulCurve,
      errorMessage: ulWarning,
    });
  } catch (err) {
    if (signal.aborted || (err instanceof Error && err.name === 'AbortError')) {
      emit({ phase: 'cancelled', currentMbps: 0 });
      return;
    }
    emit({
      phase: 'error',
      currentMbps: 0,
      errorMessage:
        err instanceof Error
          ? err.message
          : 'Speed test could not reach the test server. Please try again.',
    });
  }
}

export async function runDataWaster(
  signal: AbortSignal,
  targetBytes: number | null,
  threads: number,
  onProgress: (update: DataWasterProgress) => void,
): Promise<void> {
  const safeThreads = Math.max(1, Math.min(4, Math.round(threads)));
  let bytesDownloaded = 0;
  let lastWindowBytes = 0;
  const startedAt = performance.now();
  let lastSampleAt = startedAt;
  const curve: number[] = [];
  let finished = false;
  let lastError: string | undefined;

  const emit = (status: DataWasterProgress['status']) => {
    const now = performance.now();
    const elapsedSec = Math.max(0.05, (now - startedAt) / 1000);
    const windowSec = Math.max(0.1, (now - lastSampleAt) / 1000);
    const instMbps =
      status === 'running'
        ? ((bytesDownloaded - lastWindowBytes) * 8) / windowSec / 1_000_000
        : 0;
    const avgMbps = (bytesDownloaded * 8) / elapsedSec / 1_000_000;
    if (status === 'running' && now - lastSampleAt >= 300) {
      lastWindowBytes = bytesDownloaded;
      lastSampleAt = now;
      curve.push(Math.round(instMbps * 10) / 10);
      if (curve.length > 36) curve.shift();
    }
    onProgress({
      status,
      bytesDownloaded,
      targetBytes,
      currentMbps: Math.round(instMbps * 10) / 10,
      avgMbps: Math.round(avgMbps * 10) / 10,
      elapsedSec,
      activeThreads: status === 'running' ? safeThreads : 0,
      curve: [...curve],
      errorMessage: lastError,
    });
  };

  const ticker = window.setInterval(() => {
    if (!finished) emit('running');
  }, 300);

  const worker = async (id: number) => {
    let seq = 0;
    while (!finished && !signal.aborted) {
      if (targetBytes !== null && bytesDownloaded >= targetBytes) {
        finished = true;
        break;
      }
      seq += 1;
      const remaining = targetBytes !== null ? Math.max(1_000_000, targetBytes - bytesDownloaded) : 100_000_000;
      const hintBytes = Math.min(100_000_000, remaining);
      try {
        const { response: resp } = await openResilientDownloadStream(
          signal,
          hintBytes,
          id * 1000 + seq,
        );
        if (resp.body) {
          const reader = resp.body.getReader();
          while (!finished && !signal.aborted) {
            const { done, value } = await reader.read();
            if (done) break;
            if (value) {
              bytesDownloaded += value.byteLength;
              trafficTracker.recordRx(value.byteLength);
              if (targetBytes !== null && bytesDownloaded >= targetBytes) {
                finished = true;
                await reader.cancel().catch(() => {});
                break;
              }
            }
          }
        } else {
          const buf = await resp.arrayBuffer();
          bytesDownloaded += buf.byteLength;
          trafficTracker.recordRx(buf.byteLength);
        }
      } catch (e) {
        if (signal.aborted || finished) break;
        lastError = e instanceof Error ? e.message : 'Download stream interrupted';
        // Back off briefly if we hit an error before retrying
        break;
      }
    }
  };

  try {
    emit('running');
    await Promise.all(Array.from({ length: safeThreads }, (_, idx) => worker(idx)));
    finished = true;
    window.clearInterval(ticker);
    if (signal.aborted) {
      emit('cancelled');
    } else if (lastError && bytesDownloaded === 0) {
      emit('error');
    } else if (targetBytes !== null && bytesDownloaded >= targetBytes) {
      emit('complete');
    } else if (lastError) {
      emit('error');
    } else {
      emit('complete');
    }
  } finally {
    finished = true;
    window.clearInterval(ticker);
  }
}

const VIDEO_TIERS: Array<{ tier: VideoQualityCheck['tier']; label: string; resolution: string; requiredMbps: number }> = [
  { tier: '4k', label: '4K Ultra HD', resolution: '2160p · 60fps', requiredMbps: 25 },
  { tier: '1440p', label: 'QHD', resolution: '1440p · 60fps', requiredMbps: 12 },
  { tier: '1080p', label: 'Full HD', resolution: '1080p', requiredMbps: 6 },
  { tier: '720p', label: 'HD', resolution: '720p', requiredMbps: 3 },
  { tier: '480p', label: 'SD', resolution: '480p', requiredMbps: 1.5 },
];

function evaluateVideoChecks(sustainedMbps: number, minSegmentMbps: number): VideoQualityCheck[] {
  return VIDEO_TIERS.map((t) => {
    let verdict: VideoQualityCheck['verdict'] = 'buffering';
    if (sustainedMbps >= t.requiredMbps * 1.15 && minSegmentMbps >= t.requiredMbps * 0.78) {
      verdict = 'smooth';
    } else if (sustainedMbps >= t.requiredMbps * 0.85) {
      verdict = 'borderline';
    }
    return { ...t, verdict };
  });
}

export async function runVideoStreamTest(
  signal: AbortSignal,
  onProgress: (update: VideoStreamProgress) => void,
): Promise<void> {
  const segmentMbps: number[] = [];
  let startupMs: number | null = null;

  const emit = (patch: Partial<VideoStreamProgress>) => {
    onProgress({
      status: 'running',
      phaseLabel: 'Preparing stream...',
      progress: 0,
      startupMs,
      sustainedMbps: null,
      minSegmentMbps: null,
      stabilityPct: null,
      rebufferRisk: null,
      maxQualityLabel: null,
      segmentMbps: [...segmentMbps],
      checks: [],
      ...patch,
    });
  };

  try {
    // Open ONE continuous stream and slice into 6 timed video segment windows (avoids HTTP 429!)
    emit({ phaseLabel: 'Measuring initial buffer startup...', progress: 0.08 });
    const t0 = performance.now();
    const { response: resp } = await openResilientDownloadStream(signal, 100_000_000, 1);

    const totalSegments = 6;
    const segmentTargetBytes = 2_200_000;
    const maxSegMs = 1500;
    const minSegMs = 120;

    if (resp.body) {
      const reader = resp.body.getReader();
      let segBytes = 0;
      let segStart = 0;

      while (segmentMbps.length < totalSegments) {
        if (signal.aborted) throw new Error('AbortError');
        const { done, value } = await reader.read();
        if (done) {
          if (segBytes >= 100_000 && segStart > 0) {
            const sec = Math.max(0.05, (performance.now() - segStart) / 1000);
            segmentMbps.push(Math.round(((segBytes * 8) / sec / 1_000_000) * 10) / 10);
          }
          break;
        }
        const now = performance.now();
        if (startupMs === null) {
          startupMs = Math.max(1, Math.round(now - t0));
          segStart = now;
          emit({ phaseLabel: 'Streaming video segments...', progress: 0.16, startupMs });
        }
        if (value) {
          segBytes += value.byteLength;
          trafficTracker.recordRx(value.byteLength);
        }
        const segElapsedMs = now - segStart;
        if ((segBytes >= segmentTargetBytes && segElapsedMs >= minSegMs) || (segElapsedMs >= maxSegMs && segBytes > 0)) {
          const sec = Math.max(0.05, segElapsedMs / 1000);
          const mbps = Math.round(((segBytes * 8) / sec / 1_000_000) * 10) / 10;
          segmentMbps.push(mbps);
          segBytes = 0;
          segStart = now;

          const avg = segmentMbps.reduce((a, b) => a + b, 0) / segmentMbps.length;
          const minSeg = Math.min(...segmentMbps);
          const checks = evaluateVideoChecks(avg, minSeg);
          const variance =
            segmentMbps.reduce((a, b) => a + Math.pow(b - avg, 2), 0) / segmentMbps.length;
          const cv = avg > 0 ? Math.sqrt(variance) / avg : 1;
          const stabilityPct = Math.max(10, Math.min(100, Math.round((1 - Math.min(0.9, cv)) * 100)));

          emit({
            phaseLabel: `Buffering segment ${segmentMbps.length} of ${totalSegments}...`,
            progress: 0.18 + (segmentMbps.length / totalSegments) * 0.8,
            startupMs,
            sustainedMbps: Math.round(avg * 10) / 10,
            minSegmentMbps: Math.round(minSeg * 10) / 10,
            stabilityPct,
            checks,
          });
        }
      }
      await reader.cancel().catch(() => {});
    } else {
      const buf = await resp.arrayBuffer();
      startupMs = Math.max(1, Math.round(performance.now() - t0));
      trafficTracker.recordRx(buf.byteLength);
      const sec = Math.max(0.05, startupMs / 1000);
      const mbps = Math.round(((buf.byteLength * 8) / sec / 1_000_000) * 10) / 10;
      for (let i = 0; i < totalSegments; i += 1) segmentMbps.push(mbps);
    }

    if (segmentMbps.length === 0) {
      throw new Error('Video stream test received no data.');
    }

    const avg = segmentMbps.reduce((a, b) => a + b, 0) / segmentMbps.length;
    const minSeg = Math.min(...segmentMbps);
    const variance = segmentMbps.reduce((a, b) => a + Math.pow(b - avg, 2), 0) / segmentMbps.length;
    const cv = avg > 0 ? Math.sqrt(variance) / avg : 1;
    const stabilityPct = Math.max(10, Math.min(100, Math.round((1 - Math.min(0.9, cv)) * 100)));
    const checks = evaluateVideoChecks(avg, minSeg);
    const bestSmooth = checks.find((c) => c.verdict === 'smooth');
    const maxQualityLabel = bestSmooth ? `${bestSmooth.label} (${bestSmooth.resolution})` : 'Low / Buffering';
    const rebufferRisk: VideoStreamProgress['rebufferRisk'] =
      minSeg >= 12 && stabilityPct >= 75
        ? 'None'
        : minSeg >= 5 && stabilityPct >= 55
          ? 'Low'
          : minSeg >= 2.5
            ? 'Moderate'
            : 'High';

    emit({
      status: 'complete',
      phaseLabel: 'Stream analysis complete',
      progress: 1,
      startupMs,
      sustainedMbps: Math.round(avg * 10) / 10,
      minSegmentMbps: Math.round(minSeg * 10) / 10,
      stabilityPct,
      rebufferRisk,
      maxQualityLabel,
      checks,
    });
  } catch (err) {
    if (signal.aborted || (err instanceof Error && (err.name === 'AbortError' || err.message === 'AbortError'))) {
      emit({ status: 'cancelled', phaseLabel: 'Test stopped' });
      return;
    }
    emit({
      status: 'error',
      phaseLabel: 'Stream test failed',
      errorMessage: err instanceof Error ? err.message : 'Unable to reach streaming test endpoint.',
    });
  }
}

