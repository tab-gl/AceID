import React, { useEffect } from 'react';
import { StyleSheet, View, type DimensionValue, type StyleProp, type ViewStyle } from 'react-native';
import Animated, {
  Easing,
  FadeIn,
  FadeOut,
  cancelAnimation,
  useAnimatedStyle,
  useSharedValue,
  withRepeat,
  withSequence,
  withTiming,
} from 'react-native-reanimated';
import { Card as BeuiCard } from '@/components/card';
import { LoadingIndicator } from '@/design-system/loading';
import { SHAPE, SPACE } from '@/design-system/tokens';
import { useReduceMotion } from '@/motion';
import { useTheme } from '@/theme/ThemeProvider';
import { AppText } from './Text';

/** Softly pulsing skeleton block that honors system reduce-motion. */
export function SkeletonBox({
  width = '100%',
  height,
  radius = SHAPE.small,
  style,
}: {
  width?: DimensionValue;
  height: number;
  radius?: number;
  style?: StyleProp<ViewStyle>;
}) {
  const { colors } = useTheme();
  const reduce = useReduceMotion();
  const pulse = useSharedValue(0.45);

  useEffect(() => {
    if (reduce) {
      cancelAnimation(pulse);
      pulse.value = 0.55;
      return;
    }
    pulse.value = withRepeat(
      withSequence(
        withTiming(0.88, { duration: 750, easing: Easing.inOut(Easing.quad) }),
        withTiming(0.38, { duration: 750, easing: Easing.inOut(Easing.quad) }),
      ),
      -1,
      false,
    );
    return () => cancelAnimation(pulse);
  }, [pulse, reduce]);

  const animated = useAnimatedStyle(() => ({ opacity: pulse.value }));

  return (
    <Animated.View
      style={[
        { width, height, borderRadius: radius, backgroundColor: colors.border },
        animated,
        style,
      ]}
    />
  );
}

/** Expressive M3E 7-shape morphing loader paired with a calm status pill. */
export function MorphLoaderPill({ label = 'Syncing your ID' }: { label?: string }) {
  const { colors } = useTheme();
  return (
    <Animated.View entering={FadeIn.duration(220)} exiting={FadeOut.duration(160)} style={styles.pillWrap}>
      <View style={[styles.pill, { backgroundColor: colors.panel, borderColor: colors.border }]}>
        <LoadingIndicator size={22} contained accessibilityLabel={label} />
        <AppText variant="bodySmall" color={colors.muted}>
          {label}
        </AppText>
      </View>
    </Animated.View>
  );
}

/** Full layout-matched skeleton screen for HomeScreen. */
export function HomeSkeleton() {
  return (
    <Animated.View entering={FadeIn.duration(220)} exiting={FadeOut.duration(180)} style={styles.stack}>
      <MorphLoaderPill label="Loading your ID" />
      <BeuiCard variant="muted" size="compact" style={styles.cardPadLg}>
        <View style={styles.row}>
          <SkeletonBox width={60} height={60} radius={SHAPE.full} />
          <View style={styles.flexCol}>
            <SkeletonBox width="64%" height={20} radius={8} />
            <SkeletonBox width="82%" height={13} radius={6} />
            <View style={styles.chipRow}>
              <SkeletonBox width={78} height={22} radius={SHAPE.full} />
              <SkeletonBox width={104} height={22} radius={SHAPE.full} />
            </View>
          </View>
        </View>
      </BeuiCard>

      <View style={styles.statsRow}>
        {[0, 1, 2].map((i) => (
          <BeuiCard key={i} variant="outlined" size="compact" style={styles.statCard}>
            <SkeletonBox width="55%" height={11} radius={5} />
            <SkeletonBox width="42%" height={34} radius={8} />
          </BeuiCard>
        ))}
      </View>

      {[0, 1, 2].map((i) => (
        <BeuiCard key={i} variant="outlined" size="compact" style={styles.actionCard}>
          <SkeletonBox width={40} height={40} radius={SHAPE.medium} />
          <View style={styles.flexCol}>
            <SkeletonBox width="52%" height={15} radius={6} />
            <SkeletonBox width="76%" height={12} radius={5} />
          </View>
        </BeuiCard>
      ))}
    </Animated.View>
  );
}

/** Full layout-matched skeleton screen for SecurityScreen. */
export function SecuritySkeleton() {
  return (
    <Animated.View entering={FadeIn.duration(220)} exiting={FadeOut.duration(180)} style={styles.stack}>
      <MorphLoaderPill label="Checking security & devices" />
      <BeuiCard variant="muted" size="compact" style={styles.cardPadLg}>
        <View style={styles.col}>
          <SkeletonBox width="45%" height={13} radius={6} />
          <SkeletonBox width="90%" height={18} radius={7} />
          <View style={styles.chipRow}>
            <SkeletonBox width={96} height={24} radius={SHAPE.full} />
            <SkeletonBox width={96} height={24} radius={SHAPE.full} />
          </View>
        </View>
      </BeuiCard>
      {[0, 1, 2].map((i) => (
        <BeuiCard key={i} variant="outlined" size="compact" style={styles.actionCard}>
          <SkeletonBox width={38} height={38} radius={SHAPE.medium} />
          <View style={styles.flexCol}>
            <SkeletonBox width="58%" height={15} radius={6} />
            <SkeletonBox width="80%" height={12} radius={5} />
          </View>
          <SkeletonBox width={48} height={14} radius={5} />
        </BeuiCard>
      ))}
    </Animated.View>
  );
}

/** Full layout-matched skeleton screen for ConnectedAppsScreen. */
export function ConnectedAppsSkeleton() {
  return (
    <Animated.View entering={FadeIn.duration(220)} exiting={FadeOut.duration(180)} style={styles.stack}>
      <MorphLoaderPill label="Loading connected apps" />
      {[0, 1].map((i) => (
        <BeuiCard key={i} variant="outlined" size="compact" style={styles.cardPadMd}>
          <View style={styles.col}>
            <SkeletonBox width="54%" height={18} radius={7} />
            <SkeletonBox width="72%" height={12} radius={5} />
            <SkeletonBox width="88%" height={12} radius={5} />
            <SkeletonBox width={128} height={38} radius={SHAPE.full} style={styles.topGap} />
          </View>
        </BeuiCard>
      ))}
    </Animated.View>
  );
}

/** Full layout-matched skeleton screen for IdScreen. */
export function IdSkeleton() {
  return (
    <Animated.View entering={FadeIn.duration(220)} exiting={FadeOut.duration(180)} style={styles.stack}>
      <MorphLoaderPill label="Loading profile" />
      <BeuiCard variant="muted" size="compact" style={styles.cardPadLg}>
        <View style={styles.col}>
          <View style={styles.row}>
            <SkeletonBox width={68} height={68} radius={SHAPE.full} />
            <View style={styles.flexCol}>
              <SkeletonBox width="60%" height={20} radius={8} />
              <SkeletonBox width="44%" height={13} radius={6} />
              <SkeletonBox width="78%" height={13} radius={6} />
            </View>
          </View>
          <SkeletonBox width="100%" height={46} radius={SHAPE.full} style={styles.topGap} />
        </View>
      </BeuiCard>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  stack: { gap: SPACE.md },
  pillWrap: { alignItems: 'center' },
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: SPACE.xs,
    borderWidth: 1,
    borderRadius: SHAPE.full,
    paddingVertical: 6,
    paddingHorizontal: 14,
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: SPACE.md },
  col: { gap: SPACE.xs },
  flexCol: { flex: 1, gap: 8 },
  chipRow: { flexDirection: 'row', gap: SPACE.xs, marginTop: 4 },
  statsRow: { flexDirection: 'row', gap: SPACE.sm },
  statCard: { flex: 1, padding: SPACE.md, gap: SPACE.sm, minHeight: 92, justifyContent: 'space-between' },
  actionCard: { flexDirection: 'row', alignItems: 'center', gap: SPACE.md, padding: SPACE.md },
  cardPadLg: { padding: SPACE.lg },
  cardPadMd: { padding: SPACE.md },
  topGap: { marginTop: SPACE.xs },
});
