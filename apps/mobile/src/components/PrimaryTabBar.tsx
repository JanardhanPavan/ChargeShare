import { Pressable, StyleSheet, Text, View } from 'react-native';
import { router } from 'expo-router';
import { useThemeStyles } from '../preferences/Appearance';

type MainTab = 'explore' | 'bookings' | 'host' | 'account';

const TABS = [
  { key: 'explore', label: 'Explore', glyph: '⌖', route: '/' },
  { key: 'bookings', label: 'Bookings', glyph: '▤', route: '/bookings' },
  { key: 'host', label: 'Host', glyph: '＋', route: '/owner' },
  { key: 'account', label: 'Account', glyph: '●', route: '/account' },
] as const;

export default function PrimaryTabBar({ active }: { active: MainTab }) {
  const styles = useThemeStyles(baseStyles);
  return (
    <View accessibilityRole="tablist" accessibilityLabel="Primary navigation" style={styles.bar}>
      {TABS.map((tab) => {
        const selected = tab.key === active;
        return (
          <Pressable
            key={tab.key}
            accessibilityRole="button"
            accessibilityLabel={tab.label}
            accessibilityState={{ selected }}
            onPress={() => router.push(tab.route)}
            style={styles.item}
          >
            <Text style={[styles.glyph, selected && styles.selectedGlyph]}>{tab.glyph}</Text>
            <Text style={[styles.label, selected && styles.selectedLabel]}>{tab.label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const baseStyles = StyleSheet.create({
  bar: { flexDirection: 'row', justifyContent: 'space-around', borderTopWidth: 1, borderColor: '#e3eae5', backgroundColor: '#fff', paddingTop: 9, paddingBottom: 4, paddingHorizontal: 8, maxWidth: 720, width: '100%', alignSelf: 'center' },
  item: { minWidth: 68, minHeight: 42, alignItems: 'center', justifyContent: 'center', gap: 1 },
  glyph: { color: '#68766f', fontSize: 17, lineHeight: 20 },
  selectedGlyph: { color: '#176b4d' },
  label: { color: '#68766f', fontSize: 9, fontWeight: '600' },
  selectedLabel: { color: '#176b4d', fontWeight: '800' },
});
