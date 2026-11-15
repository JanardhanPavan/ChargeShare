import { createElement, type ChangeEvent, type CSSProperties } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { useAppearance, useThemeStyles } from '../preferences/Appearance';

type Props = {
  label: string;
  value: string;
  onChangeText: (value: string) => void;
};

export default function LocalDateTimeField({ label, value, onChangeText }: Props) {
  const styles = useThemeStyles(baseStyles);
  const { isDark } = useAppearance();
  const inputStyle: CSSProperties = {
    boxSizing: 'border-box',
    width: '100%',
    minHeight: 48,
    padding: '10px 11px',
    border: `1px solid ${isDark ? '#39483f' : '#dfe7e1'}`,
    borderRadius: 10,
    color: isDark ? '#edf4ef' : '#15251f',
    backgroundColor: isDark ? '#1b2720' : '#fff',
    fontFamily: 'inherit',
    fontSize: 14,
  };

  const input = createElement('input', {
    type: 'datetime-local',
    'aria-label': label,
    value,
    step: 60,
    onChange: (event: ChangeEvent<HTMLInputElement>) => onChangeText(event.currentTarget.value),
    style: inputStyle,
  });

  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      {input}
    </View>
  );
}

const baseStyles = StyleSheet.create({
  field: { marginBottom: 13 },
  label: { color: '#15251f', fontSize: 12, fontWeight: '700', marginBottom: 6 },
});
