import React, { useState } from 'react';
import { Linking, StyleSheet, View } from 'react-native';
import Animated, { FadeIn, FadeOut, LinearTransition } from 'react-native-reanimated';
import { useAuth } from '@/auth/AuthProvider';
import { errorMessage } from '@/api/errors';
import { webUrl, WEB } from '@/config';
import {
  approveLoginRequest,
  fetchIdentityControl,
  fetchSecurity,
  logoutOtherDevices,
  rejectLoginRequest,
  revokeDevice,
  setLoginApprovalEnabled,
  type ActivityEntry,
  type Device,
  type IdentityControl,
  type PendingLoginApproval,
} from '@/api/queries';
import { shortDate } from '@/api/json';
import { useLoader } from '@/api/useLoader';
import { AnimatedBadge } from '@/components/animated-badge';
import { Switch } from '@/components/switch';
import { SPACE } from '@/design-system/tokens';
import { useTheme } from '@/theme/ThemeProvider';
import type { ScreenProps } from '@/navigation/MainShell';
import { DataRow } from '@/ui/DataRow';
import { Button, Card, EmptyState, ErrorState, Eyebrow, SectionHeader } from '@/ui/primitives';
import { SecuritySkeleton } from '@/ui/Skeleton';
import { PageScroll } from '@/ui/PageScroll';
import { Sheet } from '@/ui/Sheet';
import { TextField } from '@/ui/TextField';
import { AppText } from '@/ui/Text';
import { useToast } from '@/ui/Toast';
import { haptic } from '@/ui/haptics';

interface SecurityBundle {
  devices: Device[];
  activity: ActivityEntry[];
  partialError: string | null;
  control: IdentityControl | null;
}

type PasswordAction =
  | { kind: 'revoke-device'; device: Device }
  | { kind: 'logout-others' };

const SPRING_LAYOUT = LinearTransition.springify();

export function SecurityScreen({ active }: ScreenProps) {
  const { colors } = useTheme();
  const { api } = useAuth();
  const toast = useToast();
  const [busyId, setBusyId] = useState<string | null>(null);
  const [togglingApproval, setTogglingApproval] = useState(false);
  const [passwordAction, setPasswordAction] = useState<PasswordAction | null>(null);
  const [password, setPassword] = useState('');
  const [submittingPassword, setSubmittingPassword] = useState(false);

  const loader = useLoader<SecurityBundle>(
    async () => {
      const [sec, ctrl] = await Promise.allSettled([fetchSecurity(api), fetchIdentityControl(api)]);
      if (sec.status === 'rejected') throw sec.reason;
      return {
        ...sec.value,
        control: ctrl.status === 'fulfilled' ? ctrl.value : null,
      };
    },
    'Could not load your security activity.',
    active,
  );

  const data = loader.data;
  const control = data?.control ?? null;
  const error = loader.error ?? data?.partialError ?? null;

  const onToggleLoginApproval = async (next: boolean) => {
    if (togglingApproval) return;
    haptic.select();
    setTogglingApproval(true);
    try {
      await setLoginApprovalEnabled(api, next);
      toast.show(next ? 'Login approval protection enabled.' : 'Login approval protection paused.', 'success');
      loader.reload();
    } catch (cause) {
      toast.show(errorMessage(cause, 'Could not update login approval setting.'), 'danger');
    } finally {
      setTogglingApproval(false);
    }
  };

  const onHandleApproval = async (item: PendingLoginApproval, decision: 'approve' | 'reject') => {
    setBusyId(item.id);
    try {
      if (decision === 'approve') {
        await approveLoginRequest(api, item.id);
        toast.show(`Approved sign-in from ${item.browser}.`, 'success');
      } else {
        await rejectLoginRequest(api, item.id);
        toast.show(`Rejected sign-in from ${item.browser}.`, 'neutral');
      }
      loader.reload();
    } catch (cause) {
      toast.show(errorMessage(cause, 'Could not update sign-in request.'), 'danger');
    } finally {
      setBusyId(null);
    }
  };

  const closePasswordSheet = () => {
    setPasswordAction(null);
    setPassword('');
  };

  const onConfirmPasswordAction = async () => {
    if (!passwordAction || !password.trim() || submittingPassword) return;
    setSubmittingPassword(true);
    try {
      if (passwordAction.kind === 'revoke-device') {
        await revokeDevice(api, passwordAction.device.id, password);
        toast.show(`${passwordAction.device.name} signed out.`, 'success');
      } else {
        await logoutOtherDevices(api, password);
        toast.show('All other devices signed out.', 'success');
      }
      closePasswordSheet();
      loader.reload();
    } catch (cause) {
      toast.show(errorMessage(cause, 'Could not verify your password.'), 'danger');
    } finally {
      setSubmittingPassword(false);
    }
  };

  return (
    <>
      <Sheet
        visible={passwordAction !== null}
        onDismiss={closePasswordSheet}
        title={passwordAction?.kind === 'revoke-device' ? 'Sign out this device?' : 'Sign out other devices?'}
      >
        <View style={styles.sheetBody}>
          <AppText variant="bodyMedium" color={colors.muted}>
            {passwordAction?.kind === 'revoke-device'
              ? `Enter your Ace ID password to end the session on ${passwordAction.device.name}.`
              : 'Enter your Ace ID password to revoke every other active browser session.'}
          </AppText>
          <TextField
            label="Ace ID password"
            value={password}
            onChangeText={setPassword}
            secureTextEntry
            autoCapitalize="none"
            autoComplete="current-password"
            placeholder="Enter password"
          />
          <Button
            label={submittingPassword ? 'Confirming' : passwordAction?.kind === 'revoke-device' ? 'Sign out device' : 'Sign out others'}
            variant="danger"
            loading={submittingPassword}
            disabled={!password.trim()}
            fullWidth
            onPress={onConfirmPasswordAction}
          />
        </View>
      </Sheet>

      <PageScroll
        eyebrow="Security"
        title="Identity control."
        subtitle="Approvals, protection status, active devices and recent activity."
        refreshing={loader.refreshing}
        onRefresh={loader.reload}
      >
        {loader.error ? <ErrorState message={loader.error} onRetry={loader.reload} /> : null}
        {!loader.error && data?.partialError ? <ErrorState message={data.partialError} onRetry={loader.reload} /> : null}

        {!data && loader.loading ? (
          <SecuritySkeleton />
        ) : (
          <Animated.View entering={FadeIn.duration(300)} exiting={FadeOut.duration(180)} style={styles.stack}>
            {control && control.pendingApprovals.length > 0 ? (
              <Animated.View layout={SPRING_LAYOUT} style={styles.stack}>
                <SectionHeader title="Pending sign-in approvals" count={control.pendingApprovals.length} />
                {control.pendingApprovals.map((req, index) => (
                  <Card key={req.id} index={index} raised padding={SPACE.md} style={styles.approvalCard}>
                    <View style={styles.approvalTop}>
                      <View style={styles.flex}>
                        <AppText variant="titleMedium">{req.browser}</AppText>
                        <AppText variant="bodySmall" color={colors.muted}>
                          {`${req.os} · ${req.location}`}
                        </AppText>
                      </View>
                      <AnimatedBadge size="sm" status="warning">
                        Waiting
                      </AnimatedBadge>
                    </View>
                    <View style={styles.approvalActions}>
                      <Button
                        label="Reject"
                        variant="danger"
                        disabled={busyId === req.id}
                        onPress={() => onHandleApproval(req, 'reject')}
                      />
                      <Button
                        label="Approve"
                        variant="primary"
                        loading={busyId === req.id}
                        onPress={() => onHandleApproval(req, 'approve')}
                      />
                    </View>
                  </Card>
                ))}
              </Animated.View>
            ) : null}

            {control ? (
              <Card index={0} raised padding={SPACE.lg} style={styles.controlCard}>
                <Eyebrow>Protection posture</Eyebrow>
                <View style={styles.badges}>
                  <AnimatedBadge size="sm" status={control.mfaEnabled ? 'success' : 'warning'}>
                    {control.mfaEnabled
                      ? `2FA active (${control.recoveryCodesRemaining} recovery)`
                      : '2FA not enabled'}
                  </AnimatedBadge>
                  <AnimatedBadge size="sm" status={control.passkeysCount > 0 ? 'success' : 'neutral'}>
                    {control.passkeysCount > 0
                      ? `${control.passkeysCount} passkey${control.passkeysCount === 1 ? '' : 's'}`
                      : 'No passkeys'}
                  </AnimatedBadge>
                </View>
                <View style={styles.switchRow}>
                  <View style={styles.flex}>
                    <AppText variant="titleMedium">Require login approval</AppText>
                    <AppText variant="bodySmall" color={colors.muted}>
                      Prompt for approval on unfamiliar sign-ins
                    </AppText>
                  </View>
                  <Switch
                    checked={control.loginApprovalEnabled}
                    disabled={togglingApproval}
                    onCheckedChange={onToggleLoginApproval}
                    accessibilityLabel="Require login approval"
                  />
                </View>
              </Card>
            ) : null}

            <SectionHeader title="Signed-in devices" count={data ? data.devices.length : null} />
            {data && data.devices.length === 0 && !error ? (
              <EmptyState icon="monitor" title="No device details yet" message="Sessions appear here once your ID is used on a device." />
            ) : null}
            {data?.devices.map((device: Device, index: number) => (
              <Card key={device.id} index={index} padding={SPACE.md} style={styles.deviceCard}>
                <View style={styles.deviceHeader}>
                  <View style={styles.flex}>
                    <AppText variant="titleMedium" numberOfLines={1}>
                      {device.name}
                    </AppText>
                    <AppText variant="bodySmall" color={colors.muted} numberOfLines={1}>
                      {`${device.os} · ${device.location}`}
                    </AppText>
                  </View>
                  <AppText variant="bodySmall" color={colors.muted}>
                    {shortDate(device.lastSeen)}
                  </AppText>
                </View>
                <View style={styles.deviceFooter}>
                  <View style={styles.badges}>
                    {device.current ? (
                      <AnimatedBadge size="sm" status="info">
                        Current
                      </AnimatedBadge>
                    ) : null}
                    {device.trusted ? (
                      <AnimatedBadge size="sm" status="success">
                        Trusted
                      </AnimatedBadge>
                    ) : null}
                  </View>
                  {!device.current ? (
                    <Button
                      label="Revoke"
                      variant="danger"
                      onPress={() => setPasswordAction({ kind: 'revoke-device', device })}
                    />
                  ) : null}
                </View>
              </Card>
            ))}

            {data && data.devices.length > 1 ? (
              <Button
                label="Sign out all other devices"
                variant="danger"
                icon="logout"
                fullWidth
                onPress={() => setPasswordAction({ kind: 'logout-others' })}
              />
            ) : null}

            <SectionHeader title="Recent activity" count={data ? data.activity.length : null} />
            {data && data.activity.length === 0 && !error ? (
              <EmptyState icon="history" title="Nothing recent" message="Sign-ins and security events will show up here." />
            ) : null}
            {data?.activity.slice(0, 12).map((entry, index) => (
              <DataRow
                key={entry.id}
                index={index}
                icon="history"
                title={entry.title}
                subtitle={`${entry.category} · ${entry.browser}`}
                trailing={shortDate(entry.createdAt)}
              />
            ))}

            <View style={styles.footerAction}>
              <Button
                label="Open security settings"
                variant="secondary"
                icon="external"
                fullWidth
                onPress={() => Linking.openURL(webUrl(WEB.security)).catch(() => toast.show('Could not open the Ace ID site.', 'danger'))}
              />
            </View>
          </Animated.View>
        )}
      </PageScroll>
    </>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  stack: { gap: SPACE.md },
  sheetBody: { gap: SPACE.md, paddingBottom: SPACE.sm },
  controlCard: { gap: SPACE.md },
  badges: { flexDirection: 'row', flexWrap: 'wrap', gap: SPACE.xs },
  switchRow: { flexDirection: 'row', alignItems: 'center', gap: SPACE.md },
  approvalCard: { gap: SPACE.md },
  approvalTop: { flexDirection: 'row', alignItems: 'center', gap: SPACE.sm },
  approvalActions: { flexDirection: 'row', justifyContent: 'flex-end', gap: SPACE.sm },
  deviceCard: { gap: SPACE.sm },
  deviceHeader: { flexDirection: 'row', alignItems: 'flex-start', gap: SPACE.sm },
  deviceFooter: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: SPACE.sm },
  footerAction: { marginTop: SPACE.sm },
});
