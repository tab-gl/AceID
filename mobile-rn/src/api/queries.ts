import type { AceIdApi } from './client';
import { activityLogs, firstText, objects, strings, type JsonObject } from './json';

// Typed views over the account API. The backend is authoritative; these only
// shape data for display. Field names match the Ace ID account API.

export interface Profile {
  displayName: string;
  username: string;
  email: string;
  avatarUrl: string;
  emailVerified: boolean;
}

export interface Device {
  id: string;
  name: string;
  os: string;
  location: string;
  lastSeen: string;
  current: boolean;
  trusted: boolean;
}

export interface ActivityEntry {
  id: string;
  title: string;
  category: string;
  browser: string;
  createdAt: string;
}

export interface ConnectedApp {
  grantId: string;
  name: string;
  clientUri: string;
  clientId: string;
  scopes: string[];
}

export interface PendingLoginApproval {
  id: string;
  browser: string;
  os: string;
  location: string;
  ipAddress: string;
  createdAt: string;
  expiresAt: string;
}

export interface IdentityControl {
  mfaEnabled: boolean;
  recoveryCodesRemaining: number;
  passkeysCount: number;
  loginApprovalEnabled: boolean;
  frozen: boolean;
  pendingApprovals: PendingLoginApproval[];
  emailNotificationsEnabled: boolean;
}

export function toProfile(account: JsonObject | null | undefined, fallbackName = '', fallbackEmail = ''): Profile {
  return {
    displayName: firstText(account, ['display_name'], fallbackName || 'Ace ID member'),
    username: firstText(account, ['username']),
    email: firstText(account, ['email'], fallbackEmail),
    avatarUrl: firstText(account, ['avatar_url']),
    emailVerified: account ? account.email_verified !== false : true,
  };
}

export const fetchAccount = (api: AceIdApi) => api.request('/api/account');

export async function fetchSecurity(api: AceIdApi): Promise<{ devices: Device[]; activity: ActivityEntry[]; partialError: string | null }> {
  const [devices, logs] = await Promise.allSettled([api.request('/api/account/devices'), api.request('/api/account/logs')]);
  if (devices.status === 'rejected' && logs.status === 'rejected') throw devices.reason;
  return {
    devices: devices.status === 'fulfilled' ? objects(devices.value, 'devices').map(toDevice) : [],
    activity: logs.status === 'fulfilled' ? activityLogs(logs.value).map(toActivity) : [],
    partialError:
      devices.status === 'rejected'
        ? 'Could not load signed-in devices.'
        : logs.status === 'rejected'
          ? 'Could not load recent activity.'
          : null,
  };
}

export function toDevice(device: JsonObject, index: number): Device {
  return {
    id: firstText(device, ['device_id', 'id', 'session_id'], String(index)),
    name: firstText(device, ['device_name', 'trusted_label', 'browser', 'device_type'], 'Signed-in device'),
    os: firstText(device, ['os'], 'Device'),
    location: firstText(device, ['location', 'ip_address'], 'Location unavailable'),
    lastSeen: firstText(device, ['last_seen_at', 'created_at']),
    current: Boolean(device.current ?? device.is_current),
    trusted: Boolean(device.trusted),
  };
}

export function toActivity(entry: JsonObject, index: number): ActivityEntry {
  return {
    id: firstText(entry, ['id'], String(index)),
    title: firstText(entry, ['name', 'event_type'], 'ID activity'),
    category: firstText(entry, ['category'], 'id'),
    browser: firstText(entry, ['browser'], 'Ace ID'),
    createdAt: firstText(entry, ['created_at']),
  };
}

export function toPendingApproval(entry: JsonObject, index: number): PendingLoginApproval {
  return {
    id: firstText(entry, ['id', 'request_id'], String(index)),
    browser: firstText(entry, ['browser', 'device_name'], 'New sign-in'),
    os: firstText(entry, ['os'], 'Browser'),
    location: firstText(entry, ['location', 'ip_address'], 'Unknown location'),
    ipAddress: firstText(entry, ['ip_address']),
    createdAt: firstText(entry, ['created_at']),
    expiresAt: firstText(entry, ['expires_at']),
  };
}

export async function fetchIdentityControl(api: AceIdApi): Promise<IdentityControl> {
  try {
    const summary = await api.request('/api/account/identity-control');
    const mfa = (summary.mfa && typeof summary.mfa === 'object' ? summary.mfa : {}) as JsonObject;
    return {
      mfaEnabled: Boolean(mfa.enabled),
      recoveryCodesRemaining: Number(mfa.recovery_codes_remaining ?? 0),
      passkeysCount: Number(summary.passkeys_count ?? 0),
      loginApprovalEnabled: Boolean(summary.login_approval_enabled),
      frozen: Boolean(summary.frozen),
      pendingApprovals: objects(summary, 'pending_approvals').map(toPendingApproval),
      emailNotificationsEnabled: summary.account_notifications_enabled !== false,
    };
  } catch {
    // Graceful fallback if talking to an older backend before /identity-control is deployed.
    const [mfaRes, passkeysRes, approvalsRes, approvalSettingsRes, emailPrefRes] = await Promise.allSettled([
      api.request('/api/account/mfa'),
      api.request('/api/account/passkeys'),
      api.request('/api/account/login-approvals'),
      api.request('/api/account/login-approval-settings'),
      api.request('/api/account/email-preferences'),
    ]);
    const mfaVal = mfaRes.status === 'fulfilled' ? mfaRes.value : {};
    const passkeysVal = passkeysRes.status === 'fulfilled' ? objects(passkeysRes.value, 'passkeys') : [];
    const approvalsVal = approvalsRes.status === 'fulfilled' ? objects(approvalsRes.value, 'requests') : [];
    const settingsVal = approvalSettingsRes.status === 'fulfilled' ? approvalSettingsRes.value : {};
    const emailVal = emailPrefRes.status === 'fulfilled' ? emailPrefRes.value : {};
    return {
      mfaEnabled: Boolean(mfaVal.enabled),
      recoveryCodesRemaining: Number(mfaVal.recovery_codes_remaining ?? 0),
      passkeysCount: passkeysVal.length,
      loginApprovalEnabled: Boolean(settingsVal.enabled),
      frozen: Boolean(settingsVal.frozen),
      pendingApprovals: approvalsVal.map(toPendingApproval),
      emailNotificationsEnabled: emailVal.account_notifications_enabled !== false,
    };
  }
}

export async function fetchConnectedApps(api: AceIdApi): Promise<ConnectedApp[]> {
  const response = await api.request('/api/account/connected-apps');
  return objects(response, 'connectedApps').map((app, index) => ({
    grantId: firstText(app, ['grantId']),
    name: firstText(app, ['clientName'], 'Connected app'),
    clientUri: firstText(app, ['clientUri']),
    clientId: firstText(app, ['clientId'], String(index)),
    scopes: strings(app, 'scopes'),
  }));
}

export function revokeConnectedApp(api: AceIdApi, grantId: string) {
  return api.request(`/api/account/connected-apps/${encodeURIComponent(grantId)}`, { method: 'DELETE' });
}

/** POSTs only the fields that actually changed. Username and email are never resent unnecessarily. */
export function saveProfile(api: AceIdApi, changes: JsonObject) {
  return api.request('/api/account', { method: 'POST', body: changes });
}

export function revokeDevice(api: AceIdApi, deviceId: string, password: string) {
  return api.request(`/api/account/devices/${encodeURIComponent(deviceId)}`, {
    method: 'DELETE',
    body: { password },
  });
}

export function logoutOtherDevices(api: AceIdApi, password: string) {
  return api.request('/api/account/devices/logout-others', {
    method: 'POST',
    body: { password },
  });
}

export function approveLoginRequest(api: AceIdApi, id: string, approvalCode?: string) {
  return api.request(`/api/account/login-approvals/${encodeURIComponent(id)}/approve`, {
    method: 'POST',
    body: approvalCode ? { approval_code: approvalCode } : {},
  });
}

export function rejectLoginRequest(api: AceIdApi, id: string) {
  return api.request(`/api/account/login-approvals/${encodeURIComponent(id)}/reject`, {
    method: 'POST',
    body: {},
  });
}

export function setLoginApprovalEnabled(api: AceIdApi, enabled: boolean) {
  return api.request('/api/account/login-approval-settings', {
    method: 'PATCH',
    body: { enabled },
  });
}

export function setEmailNotificationsEnabled(api: AceIdApi, enabled: boolean) {
  return api.request('/api/account/email-preferences', {
    method: 'PATCH',
    body: { account_notifications_enabled: enabled },
  });
}

export function resendVerificationEmail(api: AceIdApi) {
  return api.request('/api/email-verification/send', { method: 'POST', body: {} });
}

export function freezeAccount(api: AceIdApi, password: string) {
  return api.request('/api/account/freeze', { method: 'POST', body: { password } });
}

export async function checkUsernameAvailability(api: AceIdApi, username: string): Promise<boolean> {
  const clean = username.trim();
  if (!clean) return false;
  const response = await api.request(`/api/username-availability?username=${encodeURIComponent(clean)}`);
  return Boolean(response.available);
}
