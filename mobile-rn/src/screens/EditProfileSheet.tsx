import React, { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { useAuth } from '@/auth/AuthProvider';
import { errorMessage } from '@/api/errors';
import { checkUsernameAvailability, saveProfile } from '@/api/queries';
import type { JsonObject } from '@/api/json';
import { AnimatedBadge } from '@/components/animated-badge';
import { LoadingIndicator } from '@/design-system/loading';
import { SPACE } from '@/design-system/tokens';
import { Button } from '@/ui/primitives';
import { Sheet } from '@/ui/Sheet';
import { TextField } from '@/ui/TextField';

export interface ProfileForm {
  displayName: string;
  username: string;
  email: string;
  avatarUrl: string;
}

/** Edits the profile. Only changed fields are sent, so username and email are never resent. */
export function EditProfileSheet({
  visible,
  initial,
  onDismiss,
  onSaved,
  onError,
}: {
  visible: boolean;
  initial: ProfileForm;
  onDismiss: () => void;
  onSaved: () => void;
  onError: (message: string) => void;
}) {
  const { api } = useAuth();
  const [form, setForm] = useState<ProfileForm>(initial);
  const [saving, setSaving] = useState(false);
  const [usernameStatus, setUsernameStatus] = useState<'idle' | 'checking' | 'available' | 'taken'>('idle');

  // Reset from the latest loaded values each time the sheet opens.
  useEffect(() => {
    if (visible) {
      setForm(initial);
      setUsernameStatus('idle');
    }
    // Only re-seed when the sheet opens or the source values change.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [visible, initial.displayName, initial.username, initial.email, initial.avatarUrl]);

  // Debounced live username availability check when username is edited.
  useEffect(() => {
    const candidate = form.username.trim();
    if (!visible || !candidate || candidate === initial.username.trim()) {
      setUsernameStatus('idle');
      return;
    }
    let cancelled = false;
    setUsernameStatus('checking');
    const handle = setTimeout(() => {
      checkUsernameAvailability(api, candidate)
        .then((ok) => {
          if (!cancelled) setUsernameStatus(ok ? 'available' : 'taken');
        })
        .catch(() => {
          if (!cancelled) setUsernameStatus('idle');
        });
    }, 350);
    return () => {
      cancelled = true;
      clearTimeout(handle);
    };
  }, [api, form.username, initial.username, visible]);

  const changes = (): JsonObject => {
    const values: JsonObject = {};
    if (form.displayName.trim() !== initial.displayName.trim()) values.display_name = form.displayName.trim();
    if (form.username.trim() !== initial.username.trim()) values.username = form.username.trim();
    if (form.email.trim() !== initial.email.trim()) values.email = form.email.trim();
    if (form.avatarUrl.trim() !== initial.avatarUrl.trim()) values.avatar_url = form.avatarUrl.trim();
    return values;
  };
  const pending = Object.keys(changes()).length > 0;
  const blockedByUsername = usernameStatus === 'taken';

  const save = async () => {
    const values = changes();
    if (Object.keys(values).length === 0 || blockedByUsername) return;
    setSaving(true);
    try {
      await saveProfile(api, values);
      onSaved();
    } catch (cause) {
      onError(errorMessage(cause, 'Could not save your changes.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Sheet visible={visible} onDismiss={onDismiss} title="Edit your ID">
      <View style={styles.body}>
        <TextField label="Display name" value={form.displayName} onChangeText={(v) => setForm({ ...form, displayName: v })} autoComplete="name" />
        <View style={styles.usernameWrap}>
          <TextField
            label="Username"
            value={form.username}
            onChangeText={(v) => setForm({ ...form, username: v })}
            prefix="@"
            autoCapitalize="none"
            autoComplete="username"
            error={usernameStatus === 'taken' ? 'That username is already taken.' : false}
          />
          {usernameStatus === 'checking' ? (
            <View style={styles.statusRow}>
              <LoadingIndicator size={16} accessibilityLabel="Checking username" />
            </View>
          ) : usernameStatus === 'available' ? (
            <View style={styles.statusRow}>
              <AnimatedBadge size="sm" status="success">
                Username available
              </AnimatedBadge>
            </View>
          ) : null}
        </View>
        <TextField
          label="Email"
          value={form.email}
          onChangeText={(v) => setForm({ ...form, email: v })}
          keyboardType="email-address"
          autoCapitalize="none"
          autoComplete="email"
        />
        <TextField
          label="Avatar URL"
          value={form.avatarUrl}
          onChangeText={(v) => setForm({ ...form, avatarUrl: v })}
          keyboardType="url"
          autoCapitalize="none"
          placeholder="https://"
        />
        <Button
          label={pending ? 'Save changes' : 'Nothing to save'}
          disabled={!pending || blockedByUsername}
          loading={saving}
          fullWidth
          onPress={save}
        />
      </View>
    </Sheet>
  );
}

const styles = StyleSheet.create({
  body: { gap: SPACE.lg, paddingBottom: SPACE.sm },
  usernameWrap: { gap: SPACE.xs },
  statusRow: { flexDirection: 'row', alignItems: 'center' },
});
