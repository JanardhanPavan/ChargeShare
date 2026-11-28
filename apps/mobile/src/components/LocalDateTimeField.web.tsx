import type { CSSProperties } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { formatLocalDateTime } from '../discovery/localDateTime';
import { useThemeStyles } from '../preferences/Appearance';

type Props = {
  label: string;
  value: string;
  onChangeText: (value: string) => void;
};

export default function LocalDateTimeField({ label, value, onChangeText }: Props) {
  const styles = useThemeStyles(baseStyles);
  const [date, time] = value.split('T');

  function update(part: 'date' | 'time', nextValue: string) {
    const fallback = formatLocalDateTime(new Date(Date.now() + 60 * 60_000));
    const [fallbackDate, fallbackTime] = fallback.split('T');
    onChangeText(`${part === 'date' ? nextValue : date || fallbackDate}T${part === 'time' ? nextValue : time || fallbackTime}`);
  }

  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <View style={styles.controls}>
        <View style={styles.control}>
          <Text style={styles.controlCaption}>Date</Text>
          <input
            aria-label={`${label} date`}
            type="date"
            value={date ?? ''}
            onChange={(event) => update('date', event.currentTarget.value)}
            style={inputStyle}
          />
        </View>
        <View style={styles.control}>
          <Text style={styles.controlCaption}>Time</Text>
          <input
            aria-label={`${label} time`}
            type="time"
            value={time?.slice(0, 5) ?? ''}
            onChange={(event) => update('time', event.currentTarget.value)}
            style={inputStyle}
          />
        </View>
      </View>
    </View>
  );
}

const baseStyles = StyleSheet.create({
  field: { marginBottom: 13 },
  label: { color: '#15251f', fontSize: 12, fontWeight: '700', marginBottom: 6 },
  controls: { flexDirection: 'row', gap: 9 },
  control: { flex: 1, minHeight: 54, justifyContent: 'center', borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, paddingHorizontal: 11, paddingVertical: 8, backgroundColor: '#fff' },
  controlCaption: { color: '#68766f', fontSize: 10, fontWeight: '700', marginBottom: 3 },
});

const inputStyle: CSSProperties = {
  boxSizing: 'border-box', width: '100%', minHeight: 28, color: '#15251f', fontFamily: 'inherit',
  fontSize: 13, fontWeight: 700, border: 0, backgroundColor: 'transparent', padding: 0,
};
