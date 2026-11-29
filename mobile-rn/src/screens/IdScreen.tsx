import React, { useRef, useState } from 'react';
import { Linking, StyleSheet, View } from 'react-native';
import Animated, { FadeIn, FadeOut } from 'react-native-reanimated';
import { useAuth } from '@/auth/AuthProvider';
import { errorMessage } from '@/api/errors';
import {
  fetchAccount,
  fetchIdentityControl,
  freezeAccount,
  setEmailNotificationsEnabled,
  toProfile,
  type Profile,
} from '@/api/queries';
import { useLoader } from '@/api/useLoader';
import { Switch } from '@/components/switch';
import { webUrl, WEB } from '@/config';
import { useEnter } from '@/motion';
import { HAIRLINE, SHAPE, SPACE } from '@/design-system/tokens';
import { useTheme } from '@/theme/ThemeProvider';
import type { ScreenProps } from '@/navigation/MainShell';
import { Icon } from '@/icons/Icon';
import { haptic } from '@/ui/haptics';
import { ActionRow, Avatar, Button, Card, ErrorState, Eyebrow, Rule } from '@/ui/primitives';
import { IdSkeleton } from '@/ui/Skeleton';
import { PageScroll } from '@/ui/PageScroll';
import { ConfirmSheet, Sheet } from '@/ui/Sheet';
import { TextField } from '@/ui/TextField';
import { useToast } from '@/ui/Toast';
import { AppText } from '@/ui/Text';
import { EditProfileSheet, type ProfileForm } from './EditProfileSheet';

interface IdBundle {
  profile: Profile;
  emailNotificationsEnabled: boolean;
}

export function IdScreen({ active }: ScreenProps) {
  const { colors, toggleMode, mode } = useTheme();
  const { api, profile: session, signOut } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState(false);
  const [confirmOut, setConfirmOut] = useState(false);
  const [freezeOpen, setFreezeOpen] = useState(false);
  const [freezePassword, setFreezePassword] = useState('');
  const [freezing, setFreezing] = useState(false);
  const [togglingAlerts, setTogglingAlerts] = useState(false);

  const loader = useLoader<IdBundle>(
    async () => {
      const [account, control] = await Promise.allSettled([fetchAccount(api), fetchIdentityControl(api)]);
      if (account.status === 'rejected') throw account.reason;
      return {
        profile: toProfile(account.value, session?.name ?? '', session?.email ?? ''),
        emailNotificationsEnabled: control.status === 'fulfilled' ? control.value.emailNotificationsEnabled : true,
      };
    },
    'Could not load your ID.',
    active,
  );
  const profile = loader.data?.profile ?? null;
  const alertsEnabled = loader.data?.emailNotificationsEnabled ?? true;
  const form: ProfileForm = {
    displayName: profile?.displayName ?? '',
    username: profile?.username ?? '',
    email: profile?.email ?? '',
    avatarUrl: profile?.avatarUrl ?? '',
  };
  const open = (path: string) =>
    Linking.openURL(webUrl(path)).catch(() => toast.show('Could not open the Ace ID site.', 'danger'));

  const onToggleAlerts = async (next: boolean) => {
    if (togglingAlerts) return;
    haptic.select();
    setTogglingAlerts(true);
    try {
      await setEmailNotificationsEnabled(api, next);
      toast.show(next ? 'Security email alerts enabled.' : 'Security email alerts paused.', 'success');
      loader.reload();
    } catch (cause) {
      toast.show(errorMessage(cause, 'Could not update email preferences.'), 'danger');
    } finally {
      setTogglingAlerts(false);
    }
  };

  const onFreeze = async () => {
    if (!freezePassword.trim() || freezing) return;
    setFreezing(true);
    try {
      await freezeAccount(api, freezePassword);
      setFreezeOpen(false);
      setFreezePassword('');
      toast.show('Your Ace ID has been frozen.', 'neutral');
      signOut();
    } catch (cause) {
      toast.show(errorMessage(cause, 'Could not freeze your ID.'), 'danger');
    } finally {
      setFreezing(false);
    }
  };

  return (
    <>
      <EditProfileSheet
        visible={editing}
        initial={form}
        onDismiss={() => setEditing(false)}
        onSaved={() => {
          setEditing(false);
          toast.show('Your ID was updated.', 'success');
          loader.reload();
        }}
        onError={(message) => toast.show(message, 'danger')}
      />
      <ConfirmSheet
        visible={confirmOut}
        title="Sign out of Ace ID?"
        message="This signs out of the app and revokes its tokens. Your ID stays intact."
        confirmLabel="Sign out"
        destructive
        onCancel={() => setConfirmOut(false)}
        onConfirm={() => {
          setConfirmOut(false);
          signOut();
        }}
      />
      <Sheet
        visible={freezeOpen}
        onDismiss={() => {
          setFreezeOpen(false);
          setFreezePassword('');
        }}
        title="Freeze your Ace ID?"
      >
        <View style={styles.sheetBody}>
          <AppText variant="bodyMedium" color={colors.muted}>
            Freezing immediately signs out every session and blocks new sign-ins until you unfreeze via email.
          </AppText>
          <TextField
            label="Ace ID password"
            value={freezePassword}
            onChangeText={setFreezePassword}
            secureTextEntry
            autoCapitalize="none"
            autoComplete="current-password"
            placeholder="Enter password to confirm"
          />
          <Button
            label={freezing ? 'Freezing ID' : 'Freeze Ace ID'}
            variant="danger"
            loading={freezing}
            disabled={!freezePassword.trim()}
            fullWidth
            onPress={onFreeze}
          />
        </View>
      </Sheet>

      <PageScroll
        eyebrow="Account"
        title="Your ID."
        subtitle="Personal details, appearance and account controls."
        refreshing={loader.refreshing}
        onRefresh={loader.reload}
      >
        {loader.error ? <ErrorState message={loader.error} onRetry={loader.reload} /> : null}

        {!profile && loader.loading ? (
          <IdSkeleton />
        ) : (
          <Animated.View entering={FadeIn.duration(280)} exiting={FadeOut.duration(180)} style={styles.stack}>
            {profile ? (
              <Card index={0} raised padding={SPACE.lg} style={styles.cardGap}>
                <View style={styles.identity}>
                  <Avatar name={profile.displayName} url={profile.avatarUrl} size={68} />
                  <View style={styles.identityText}>
                    <AppText variant="title" numberOfLines={1}>
                      {profile.displayName}
                    </AppText>
                    <AppText variant="bodySmall" color={colors.muted} numberOfLines={1}>
                      {profile.username ? `@${profile.username}` : 'No username yet'}
                    </AppText>
                    <AppText variant="bodySmall" color={colors.muted} numberOfLines={1}>
                      {profile.email || 'No email'}
                    </AppText>
                  </View>
                </View>
                <Button label="Edit profile" icon="edit" variant="secondary" fullWidth disabled={loader.loading} onPress={() => setEditing(true)} />
              </Card>
            ) : null}

            <Eyebrow>Preferences</Eyebrow>
            <AppearanceRow index={1} dark={mode === 'dark'} onToggle={(origin) => toggleMode(origin)} />
            <Card index={2} padding={SPACE.md} style={styles.row}>
              <View style={[styles.tile, { borderColor: colors.border }]}>
                <Icon name="bell" size={20} color={colors.content} />
              </View>
              <View style={styles.flex}>
                <AppText variant="titleMedium">Security email alerts</AppText>
                <AppText variant="bodySmall" color={colors.muted}>
                  Receive emails about sign-ins and security changes
                </AppText>
              </View>
              <Switch
                checked={alertsEnabled}
                disabled={togglingAlerts}
                onCheckedChange={onToggleAlerts}
                accessibilityLabel="Security email alerts"
              />
            </Card>

            <Eyebrow>Security & emergency controls</Eyebrow>
            <ActionRow index={3} icon="key" title="Password and sign-in" subtitle="Change password and recovery options" onPress={() => open(WEB.security)} />
            <ActionRow index={4} icon="fingerprint" title="Passkeys and two-factor" subtitle="Manage stronger sign-in methods" onPress={() => open(WEB.security)} />
            <ActionRow index={5} icon="shield" title="Emergency freeze ID" subtitle="Immediately lock your ID and sign out everywhere" danger onPress={() => setFreezeOpen(true)} />
            <ActionRow index={6} icon="trash" title="Delete your ID" subtitle="Permanently remove your Ace ID" danger onPress={() => open(WEB.danger)} />

            <Rule spacing={SPACE.sm} />
            <Button label="Sign out" icon="logout" variant="secondary" fullWidth onPress={() => setConfirmOut(true)} />
            <AppText variant="bodySmall" color={colors.muted} align="center">
              Sensitive security changes open in the secure Ace ID site and may ask you to sign in again.
            </AppText>
          </Animated.View>
        )}
      </PageScroll>
    </>
  );
}

function AppearanceRow({ index, dark, onToggle }: { index: number; dark: boolean; onToggle: (origin: { x: number; y: number }) => void }) {
  const { colors } = useTheme();
  const enter = useEnter(index);
  const ref = useRef<React.ComponentRef<typeof View>>(null);

  const handleToggle = () => {
    haptic.select();
    ref.current?.measureInWindow((x, y, width, height) => onToggle({ x: x + width / 2, y: y + height / 2 }));
  };

  return (
    <Animated.View style={enter}>
      <Card padding={SPACE.md} style={styles.row}>
        <View ref={ref} collapsable={false} style={styles.measureAnchor} />
        <View style={[styles.tile, { borderColor: colors.border }]}>
          <Icon name={dark ? 'moon' : 'sun'} size={20} active color={colors.content} />
        </View>
        <View style={styles.flex}>
          <AppText variant="titleMedium">Dark appearance</AppText>
          <AppText variant="bodySmall" color={colors.muted}>
            {dark ? 'Dark palette, ink on paper inverted' : 'Light palette, ink on paper'}
          </AppText>
        </View>
        <Switch checked={dark} onCheckedChange={handleToggle} accessibilityLabel="Dark appearance" />
      </Card>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  stack: { gap: SPACE.md },
  sheetBody: { gap: SPACE.md, paddingBottom: SPACE.sm },
  cardGap: { gap: SPACE.lg },
  measureAnchor: { position: 'absolute', top: '50%', right: 40, width: 4, height: 4 },
  identity: { flexDirection: 'row', alignItems: 'center', gap: SPACE.md },
  identityText: { flex: 1, gap: 2 },
  row: { flexDirection: 'row', alignItems: 'center', gap: SPACE.md },
  tile: { width: 40, height: 40, borderWidth: HAIRLINE, borderRadius: SHAPE.medium, alignItems: 'center', justifyContent: 'center' },
});
