export function countryCodeToFlag(code: string): string {
  if (!code || code.length !== 2) return '🌐';
  const upper = code.toUpperCase();
  const offset = 127397;
  return String.fromCodePoint(
    upper.charCodeAt(0) + offset,
    upper.charCodeAt(1) + offset,
  );
}

export function formatRelativeTime(timestamp: number, now: number = Date.now()): string {
  const diffSec = Math.max(0, Math.floor((now - timestamp) / 1000));
  if (diffSec < 12) return 'Just now';
  if (diffSec < 60) return `${diffSec}s ago`;
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.floor(diffMin / 60);
  return `${diffHr}h ago`;
}

export function isValidIpv4(value: string): boolean {
  const trimmed = value.trim();
  const parts = trimmed.split('.');
  if (parts.length !== 4) return false;
  return parts.every((part) => {
    if (!/^\d{1,3}$/.test(part)) return false;
    const n = Number(part);
    return n >= 0 && n <= 255;
  });
}

export function isValidIpv6(value: string): boolean {
  const trimmed = value.trim();
  if (!trimmed.includes(':')) return false;
  return /^[0-9a-fA-F:]+(%[a-zA-Z0-9._-]+)?$/.test(trimmed) && trimmed.length >= 2 && trimmed.length <= 45;
}

export function isValidDomain(value: string): boolean {
  const trimmed = value.trim().toLowerCase();
  if (trimmed.length < 3 || trimmed.length > 253) return false;
  return /^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/.test(trimmed);
}

export interface SubnetCalculation {
  input: string;
  ipAddress: string;
  cidr: number;
  networkAddress: string;
  broadcastAddress: string;
  firstUsableHost: string;
  lastUsableHost: string;
  subnetMask: string;
  wildcardMask: string;
  totalAddresses: number;
  usableHosts: number;
  ipClass: string;
  isPrivate: boolean;
  binaryIp: string;
  binaryMask: string;
}

function ipToInt(ip: string): number {
  const parts = ip.split('.').map(Number);
  return (((parts[0] << 24) >>> 0) + (parts[1] << 16) + (parts[2] << 8) + parts[3]) >>> 0;
}

function intToIp(num: number): string {
  return [
    (num >>> 24) & 255,
    (num >>> 16) & 255,
    (num >>> 8) & 255,
    num & 255,
  ].join('.');
}

function intToBinaryOctets(num: number): string {
  return [
    ((num >>> 24) & 255).toString(2).padStart(8, '0'),
    ((num >>> 16) & 255).toString(2).padStart(8, '0'),
    ((num >>> 8) & 255).toString(2).padStart(8, '0'),
    (num & 255).toString(2).padStart(8, '0'),
  ].join('.');
}

export function calculateIpv4Subnet(input: string): SubnetCalculation | null {
  const cleaned = input.trim();
  const [rawIp, rawCidr] = cleaned.includes('/') ? cleaned.split('/') : [cleaned, '24'];
  if (!isValidIpv4(rawIp)) return null;

  const cidr = Number(rawCidr);
  if (!Number.isInteger(cidr) || cidr < 0 || cidr > 32) return null;

  const ipInt = ipToInt(rawIp);
  const maskInt = cidr === 0 ? 0 : (0xffffffff << (32 - cidr)) >>> 0;
  const wildcardInt = (~maskInt) >>> 0;
  const networkInt = (ipInt & maskInt) >>> 0;
  const broadcastInt = (networkInt | wildcardInt) >>> 0;

  const totalAddresses = Math.pow(2, 32 - cidr);
  let usableHosts = Math.max(0, totalAddresses - 2);
  let firstHostInt = networkInt + 1;
  let lastHostInt = broadcastInt - 1;

  if (cidr === 32) {
    usableHosts = 1;
    firstHostInt = networkInt;
    lastHostInt = networkInt;
  } else if (cidr === 31) {
    usableHosts = 2;
    firstHostInt = networkInt;
    lastHostInt = broadcastInt;
  }

  const firstOctet = (ipInt >>> 24) & 255;
  const secondOctet = (ipInt >>> 16) & 255;

  let ipClass = 'Class E (Experimental)';
  if (firstOctet >= 1 && firstOctet <= 126) ipClass = 'Class A';
  else if (firstOctet === 127) ipClass = 'Loopback';
  else if (firstOctet >= 128 && firstOctet <= 191) ipClass = 'Class B';
  else if (firstOctet >= 192 && firstOctet <= 223) ipClass = 'Class C';
  else if (firstOctet >= 224 && firstOctet <= 239) ipClass = 'Class D (Multicast)';

  const isPrivate =
    firstOctet === 10 ||
    (firstOctet === 172 && secondOctet >= 16 && secondOctet <= 31) ||
    (firstOctet === 192 && secondOctet === 168) ||
    (firstOctet === 100 && secondOctet >= 64 && secondOctet <= 127);

  return {
    input: `${rawIp}/${cidr}`,
    ipAddress: rawIp,
    cidr,
    networkAddress: intToIp(networkInt),
    broadcastAddress: intToIp(broadcastInt),
    firstUsableHost: intToIp(firstHostInt >>> 0),
    lastUsableHost: intToIp(lastHostInt >>> 0),
    subnetMask: intToIp(maskInt),
    wildcardMask: intToIp(wildcardInt),
    totalAddresses,
    usableHosts,
    ipClass,
    isPrivate,
    binaryIp: intToBinaryOctets(ipInt),
    binaryMask: intToBinaryOctets(maskInt),
  };
}

export function getLatencyTone(ms: number | null): {
  level: 'good' | 'moderate' | 'high' | 'unknown';
  textClass: string;
  barClass: string;
  label: string;
} {
  if (ms === null) {
    return {
      level: 'unknown',
      textClass: 'text-slate-400 dark:text-slate-500',
      barClass: 'bg-slate-300 dark:bg-slate-600',
      label: 'Pending',
    };
  }
  if (ms < 80) {
    return {
      level: 'good',
      textClass: 'text-emerald-700 dark:text-emerald-400',
      barClass: 'bg-emerald-500 dark:bg-emerald-400',
      label: 'Fast',
    };
  }
  if (ms <= 180) {
    return {
      level: 'moderate',
      textClass: 'text-amber-700 dark:text-amber-400',
      barClass: 'bg-amber-500 dark:bg-amber-400',
      label: 'Fair',
    };
  }
  return {
    level: 'high',
    textClass: 'text-rose-700 dark:text-rose-400',
    barClass: 'bg-rose-500 dark:bg-rose-400',
    label: 'High',
  };
}

const COLO_MAP: Record<string, { country: string; countryCode: string }> = {
  NRT: { country: 'Japan', countryCode: 'JP' },
  HND: { country: 'Japan', countryCode: 'JP' },
  KIX: { country: 'Japan', countryCode: 'JP' },
  SIN: { country: 'Singapore', countryCode: 'SG' },
  SYD: { country: 'Australia', countryCode: 'AU' },
  SFO: { country: 'United States', countryCode: 'US' },
  LAX: { country: 'United States', countryCode: 'US' },
  SJC: { country: 'United States', countryCode: 'US' },
  SEA: { country: 'United States', countryCode: 'US' },
  JFK: { country: 'United States', countryCode: 'US' },
  EWR: { country: 'United States', countryCode: 'US' },
  IAD: { country: 'United States', countryCode: 'US' },
  ORD: { country: 'United States', countryCode: 'US' },
  DFW: { country: 'United States', countryCode: 'US' },
  FRA: { country: 'Germany', countryCode: 'DE' },
  LHR: { country: 'United Kingdom', countryCode: 'GB' },
  AMS: { country: 'Netherlands', countryCode: 'NL' },
  CDG: { country: 'France', countryCode: 'FR' },
  ICN: { country: 'South Korea', countryCode: 'KR' },
  HKG: { country: 'Hong Kong', countryCode: 'HK' },
  TPE: { country: 'Taiwan', countryCode: 'TW' },
  BOM: { country: 'India', countryCode: 'IN' },
  DEL: { country: 'India', countryCode: 'IN' },
  YYZ: { country: 'Canada', countryCode: 'CA' },
  GRU: { country: 'Brazil', countryCode: 'BR' },
};

export function resolveAirportInfo(colo?: string, fallbackCountry?: string, fallbackCode?: string): {
  code: string;
  country: string;
  countryCode: string;
} {
  if (colo && COLO_MAP[colo.toUpperCase()]) {
    const upper = colo.toUpperCase();
    return {
      code: upper,
      country: COLO_MAP[upper].country,
      countryCode: COLO_MAP[upper].countryCode,
    };
  }
  const regionDefaults: Record<string, string> = {
    JP: 'NRT',
    SG: 'SIN',
    AU: 'SYD',
    US: 'SFO',
    DE: 'FRA',
    GB: 'LHR',
    CA: 'YYZ',
    KR: 'ICN',
    IN: 'BOM',
    FR: 'CDG',
    NL: 'AMS',
    BR: 'GRU',
  };
  const code = colo?.toUpperCase() || regionDefaults[fallbackCode?.toUpperCase() || ''] || 'NRT';
  return {
    code,
    country: fallbackCountry || 'Japan',
    countryCode: fallbackCode || 'JP',
  };
}
