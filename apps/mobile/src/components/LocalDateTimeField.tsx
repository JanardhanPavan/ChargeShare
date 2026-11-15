import { useState } from 'react';
import ExpoDateTimePicker from '@expo/ui/community/datetime-picker';
import { Modal, Platform, Pressable, StyleSheet, Text, View } from 'react-native';
import { formatLocalDateTime, parseLocalDateTime } from '../discovery/localDateTime';
import { useThemeStyles } from '../preferences/Appearance';

type PickerMode = 'date' | 'time';

type Props = {
  label: string;
  value: string;
  onChangeText: (value: string) => void;
};

export default function LocalDateTimeField({ label, value, onChangeText }: Props) {
  const styles = useThemeStyles(baseStyles);
  const [activeMode, setActiveMode] = useState<PickerMode | null>(null);
  const [draft, setDraft] = useState(() => parseLocalDateTime(value) ?? new Date(Date.now() + 60 * 60_000));
  const selected = parseLocalDateTime(value);

  function openPicker(mode: PickerMode) {
    setDraft(selected ?? new Date(Date.now() + 60 * 60_000));
    setActiveMode(mode);
  }

  function commit(date: Date) {
    onChangeText(formatLocalDateTime(date));
    setActiveMode(null);
  }

  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <View style={styles.controls}>
        <Pressable accessibilityRole="button" accessibilityLabel={`Choose date for ${label}`} onPress={() => openPicker('date')} style={styles.control}>
          <Text style={styles.controlCaption}>Date</Text>
          <Text style={styles.controlValue}>{selected ? selected.toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' }) : 'Choose date'}</Text>
        </Pressable>
        <Pressable accessibilityRole="button" accessibilityLabel={`Choose time for ${label}`} onPress={() => openPicker('time')} style={styles.control}>
          <Text style={styles.controlCaption}>Time</Text>
          <Text style={styles.controlValue}>{selected ? selected.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' }) : 'Choose time'}</Text>
        </Pressable>
      </View>

      {Platform.OS === 'android' && activeMode && (
        <ExpoDateTimePicker
          value={draft}
          mode={activeMode}
          presentation="dialog"
          is24Hour
          accentColor="#176b4d"
          onValueChange={(_, date) => commit(date)}
          onDismiss={() => setActiveMode(null)}
        />
      )}

      {Platform.OS === 'ios' && (
        <Modal visible={activeMode !== null} transparent animationType="slide" onRequestClose={() => setActiveMode(null)}>
          <View style={styles.modalBackdrop}>
            <View style={styles.modalSheet}>
              <View style={styles.modalHeader}>
                <Pressable accessibilityRole="button" accessibilityLabel="Cancel date and time selection" onPress={() => setActiveMode(null)} style={styles.modalAction}>
                  <Text style={styles.modalActionText}>Cancel</Text>
                </Pressable>
                <Text style={styles.modalTitle}>{activeMode === 'date' ? 'Choose date' : 'Choose time'}</Text>
                <Pressable accessibilityRole="button" accessibilityLabel="Save selected date and time" onPress={() => commit(draft)} style={styles.modalAction}>
                  <Text style={styles.modalActionText}>Done</Text>
                </Pressable>
              </View>
              {activeMode && (
                <ExpoDateTimePicker
                  value={draft}
                  mode={activeMode}
                  display="spinner"
                  accentColor="#176b4d"
                  onValueChange={(_, date) => setDraft(date)}
                />
              )}
            </View>
          </View>
        </Modal>
      )}
    </View>
  );
}

const baseStyles = StyleSheet.create({
  field: { marginBottom: 13 },
  label: { color: '#15251f', fontSize: 12, fontWeight: '700', marginBottom: 6 },
  controls: { flexDirection: 'row', gap: 9 },
  control: { flex: 1, minHeight: 54, justifyContent: 'center', borderWidth: 1, borderColor: '#dfe7e1', borderRadius: 10, paddingHorizontal: 11, paddingVertical: 8, backgroundColor: '#fff' },
  controlCaption: { color: '#68766f', fontSize: 10, fontWeight: '700', marginBottom: 3 },
  controlValue: { color: '#15251f', fontSize: 13, fontWeight: '700' },
  modalBackdrop: { flex: 1, justifyContent: 'flex-end', backgroundColor: 'rgba(21,37,31,0.42)' },
  modalSheet: { backgroundColor: '#fff', borderTopLeftRadius: 20, borderTopRightRadius: 20, paddingHorizontal: 16, paddingBottom: 30 },
  modalHeader: { minHeight: 54, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  modalAction: { minWidth: 62, minHeight: 44, justifyContent: 'center' },
  modalActionText: { color: '#176b4d', fontSize: 14, fontWeight: '700' },
  modalTitle: { color: '#15251f', fontSize: 15, fontWeight: '800' },
});
