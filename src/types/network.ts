export type TabId = 'home' | 'lookup' | 'ping' | 'tools' | 'settings';

export type ConnectionType = 'Cellular' | 'Wi-Fi' | 'Ethernet' | 'Unknown';

export type CardId =
  | 'hero_ipv4'
  | 'ipv6'
  | 'live_ping'
  | 'global_latency'
  | 'local_network'
  | 'connection_details';

export interface IpMetadata {
  ip: string;
  version: 'IPv4' | 'IPv6';
  country: string;
  countryCode: string;
  region: string;
  city: string;
  isp: string;
  org: string;
  asn: string;
  timezone: string;
  latitude: number;
  longitude: number;
  source: string;
  isFallback: boolean;
  updatedAt: number;
}

export interface Ipv6Metadata {
  ip: string | null;
  available: boolean;
  country: string;
  countryCode: string;
  isp: string;
  area: string;
  timezone: string;
  isEstimated: boolean;
  updatedAt: number;
}

export interface PingSample {
  timestamp: number;
  latencyMs: number | null;
}

export interface PingTarget {
  id: string;
  name: string;
  host: string;
  url: string;
  samples: PingSample[];
  currentMs: number | null;
  status: 'idle' | 'probing' | 'ok' | 'timeout';
  isCustom?: boolean;
}

export interface GlobalRegionNode {
  code: string;
  city: string;
  country: string;
  countryCode: string;
  endpoint: string;
  latencyMs: number | null;
  estimatedBaselineMs: number;
  isEstimated: boolean;
  lat: number;
  lon: number;
  distanceKm: number;
  lightSpeedMinMs: number;
}

export interface LocalNetworkInfo {
  connectionType: ConnectionType;
  effectiveRadio: string; // e.g. '5G', '4G', 'Wi-Fi'
  downlinkMbps: number | null;
  localIpv4: string;
  localIpv4Source: 'webrtc' | 'sandbox-estimate';
  subnetMask: string;
  localIpv6: string;
  dnsServers: string[];
  privateDns: 'On' | 'Off';
  isSandboxedEstimate: boolean;
}

export interface ConnectionDetails {
  dataCenterCountry: string;
  dataCenterCountryCode: string;
  dataCenterCode: string;
  latencyMs: number | null;
  connectedOver: 'IPv4' | 'IPv6';
  protocol: string;
  encryption: string;
  cipher: string;
}

export interface LookupHistoryItem {
  id: string;
  query: string;
  resolvedIp: string;
  queryType: 'IPv4' | 'IPv6' | 'Domain';
  country: string;
  countryCode: string;
  region: string;
  city: string;
  isp: string;
  asn: string;
  timezone: string;
  latitude: number;
  longitude: number;
  lookedUpAt: number;
  isFallback?: boolean;
}

export interface DnsRecordResult {
  name: string;
  type: number;
  typeName: string;
  TTL: number;
  data: string;
}

export interface IpLogEntry {
  id: string;
  ip: string;
  ipv6: string | null;
  country: string;
  countryCode: string;
  isp: string;
  connectionType: ConnectionType;
  timestamp: number;
}

export interface DnsLeakResult {
  resolverIp: string;
  resolverProvider: string;
  country: string;
  countryCode: string;
  deviceDns: string[];
  privateDns: 'On' | 'Off';
  statusLabel: string;
  detail: string;
  checkedAt: number;
}

export type DataSourcePreference = 'auto' | 'ipwho' | 'ipapi' | 'fallback';

export type RefreshIntervalSec = number;

export type WidgetThemeMode = 'dark-glass' | 'light-frosted';

export interface DashboardCardConfig {
  id: CardId;
  label: string;
  visible: boolean;
}

export interface AppSettings {
  theme: 'light' | 'dark';
  widgetTheme: WidgetThemeMode;
  widgetShowLatency: boolean;
  refreshIntervalSec: RefreshIntervalSec;
  dataSource: DataSourcePreference;
  cards: DashboardCardConfig[];
}
