import { useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Download, FileUp, Upload, X } from 'lucide-react';
import { useEffect, useId, useRef, useState, type ChangeEvent } from 'react';
import { api } from '../api/client';
import type {
  ExportedMalListFile,
  ImportConflictPolicy,
  MalExportFormat,
  MalImportReport,
} from '../api/types';
import { useI18n } from '../i18n/I18nContext';
import { Button, RadioGroup, useToast, type RadioOption } from './ui';

const MAX_IMPORT_FILE_BYTES = 5 * 1024 * 1024;

export interface MalTransferModalProps {
  open: boolean;
  onClose: () => void;
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function triggerDownload(file: ExportedMalListFile): void {
  const blob = new Blob([file.content], { type: file.contentType });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = file.filename;
  anchor.click();
  URL.revokeObjectURL(url);
}

export function MalTransferModal({ open, onClose }: MalTransferModalProps) {
  const queryClient = useQueryClient();
  const { t } = useI18n();
  const { notify } = useToast();
  const titleId = useId();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const closeButtonRef = useRef<HTMLButtonElement | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);
  const [policy, setPolicy] = useState<ImportConflictPolicy>('SKIP');
  const [importing, setImporting] = useState(false);
  const [importError, setImportError] = useState<string | null>(null);
  const [report, setReport] = useState<MalImportReport | null>(null);
  const [exporting, setExporting] = useState<MalExportFormat | null>(null);

  const busy = importing || exporting !== null;

  useEffect(() => {
    if (!open) return;
    setSelectedFile(null);
    setFileError(null);
    setPolicy('SKIP');
    setImportError(null);
    setReport(null);
    setExporting(null);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
    closeButtonRef.current?.focus();
  }, [open]);

  useEffect(() => {
    if (!open) return;
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape' && !busy) {
        onClose();
      }
    }
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, busy, onClose]);

  function handleFileChange(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0] ?? null;
    setSelectedFile(null);
    setFileError(null);
    setImportError(null);
    if (!file) return;
    if (file.size > MAX_IMPORT_FILE_BYTES) {
      setFileError(t.malImportFileTooLarge);
      e.target.value = '';
      return;
    }
    setSelectedFile(file);
  }

  async function handleExport(format: MalExportFormat) {
    setExporting(format);
    try {
      const file = await api.exportMyAnimeList(format);
      triggerDownload(file);
      notify(format === 'mal-xml' ? t.malExportXmlSuccess : t.malExportJsonSuccess, 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.malExportError, 'error');
    } finally {
      setExporting(null);
    }
  }

  async function handleImport() {
    if (!selectedFile) return;
    setImporting(true);
    setImportError(null);
    try {
      const result = await api.importMalAnimeList(selectedFile, policy);
      setReport(result);
      notify(t.malImportSuccess, 'success');
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['my-list'] }),
        queryClient.invalidateQueries({ queryKey: ['user-profile'] }),
        queryClient.invalidateQueries({ queryKey: ['user-list'] }),
        queryClient.invalidateQueries({ queryKey: ['discovery'] }),
        queryClient.invalidateQueries({ queryKey: ['sequel-alerts'] }),
      ]);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : t.malImportError;
      setImportError(message);
      notify(message, 'error');
    } finally {
      setImporting(false);
    }
  }

  if (!open) return null;

  const conflictOptions: Array<RadioOption<ImportConflictPolicy>> = [
    {
      value: 'SKIP',
      label: t.malImportConflictSkipLabel,
      description: t.malImportConflictSkipDescription,
    },
    {
      value: 'OVERWRITE',
      label: t.malImportConflictOverwriteLabel,
      description: t.malImportConflictOverwriteDescription,
    },
  ];

  const metrics: Array<{ label: string; value: number }> = report
    ? [
        { label: t.malReportProcessed, value: report.totalProcessed },
        { label: t.malReportImported, value: report.imported },
        { label: t.malReportUpdated, value: report.updated },
        { label: t.malReportSkipped, value: report.skippedExisting },
        { label: t.malReportAdjusted, value: report.adjustedByDomainRules },
        { label: t.malReportUnlinked, value: report.unlinkedStubsCreated },
      ]
    : [];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-xs"
      onClick={() => {
        if (!busy) onClose();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        onClick={(e) => e.stopPropagation()}
        className="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-[6px] border border-zinc-800 bg-[#111114] p-6 shadow-2xl"
      >
        <div className="flex items-start justify-between gap-4">
          <div className="space-y-1">
            <h2 id={titleId} className="font-display text-lg font-bold text-white">
              {t.malTransferTitle}
            </h2>
            <p className="text-sm text-zinc-400">{t.malTransferSubtitle}</p>
          </div>
          <button
            ref={closeButtonRef}
            type="button"
            aria-label={t.close}
            disabled={busy}
            onClick={onClose}
            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-[4px] text-zinc-400 transition-colors hover:bg-zinc-800 hover:text-white disabled:cursor-not-allowed disabled:opacity-40"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <section className="mt-6 space-y-3 border-t border-zinc-800 pt-5">
          <div>
            <h3 className="font-display text-base font-bold text-white">{t.malExportSectionTitle}</h3>
            <p className="mt-0.5 text-sm text-zinc-400">{t.malExportSectionDescription}</p>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button
              variant="secondary"
              leftIcon={<Download className="h-3.5 w-3.5" />}
              loading={exporting === 'mal-xml'}
              loadingText={t.loading}
              disabled={exporting !== null}
              onClick={() => void handleExport('mal-xml')}
            >
              {t.malExportXml}
            </Button>
            <Button
              variant="secondary"
              leftIcon={<Download className="h-3.5 w-3.5" />}
              loading={exporting === 'mal-json'}
              loadingText={t.loading}
              disabled={exporting !== null}
              onClick={() => void handleExport('mal-json')}
            >
              {t.malExportJson}
            </Button>
          </div>
        </section>

        <section className="mt-6 space-y-4 border-t border-zinc-800 pt-5">
          <div>
            <h3 className="font-display text-base font-bold text-white">{t.malImportSectionTitle}</h3>
            <p className="mt-0.5 text-sm text-zinc-400">{t.malImportSectionDescription}</p>
          </div>

          <label className="flex cursor-pointer items-center justify-between gap-3 rounded-[4px] border border-dashed border-zinc-700 bg-[#09090B] px-4 py-3 transition-colors hover:border-[#E11D48]">
            <span className="flex min-w-0 items-center gap-3">
              <FileUp className="h-4 w-4 shrink-0 text-zinc-400" aria-hidden="true" />
              <span className="min-w-0">
                <span className="block font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                  {t.malImportChooseFile}
                </span>
                <span className="mt-1 block truncate text-xs text-zinc-200">
                  {selectedFile
                    ? `${selectedFile.name} · ${formatFileSize(selectedFile.size)}`
                    : t.malImportNoFile}
                </span>
              </span>
            </span>
            <span className="shrink-0 rounded-[4px] border border-zinc-700 px-2.5 py-1 font-mono text-[10px] uppercase tracking-wider text-zinc-300">
              .xml / .gz / .json
            </span>
            <input
              ref={fileInputRef}
              type="file"
              accept=".xml,.gz,.xml.gz,.json,application/xml,text/xml,application/gzip,application/json"
              className="sr-only"
              onChange={handleFileChange}
            />
          </label>

          {fileError && (
            <p role="alert" className="flex items-start gap-1.5 text-xs text-rose-300">
              <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
              <span>{fileError}</span>
            </p>
          )}

          <RadioGroup<ImportConflictPolicy>
            label={t.malImportConflictLabel}
            value={policy}
            options={conflictOptions}
            columns={2}
            onChange={setPolicy}
          />

          <div className="flex justify-end">
            <Button
              variant="primary"
              leftIcon={<Upload className="h-3.5 w-3.5" />}
              loading={importing}
              loadingText={t.malImportImporting}
              disabled={!selectedFile || fileError !== null}
              disabledReason={!selectedFile ? t.malImportNoFile : fileError ?? undefined}
              onClick={() => void handleImport()}
            >
              {t.malImportSubmit}
            </Button>
          </div>

          {importError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-[4px] border border-rose-500/50 bg-rose-950/25 px-3 py-2.5 text-xs text-rose-200"
            >
              <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
              <span>{importError}</span>
            </div>
          )}
        </section>

        {report && (
          <section className="mt-6 space-y-4 border-t border-zinc-800 pt-5">
            <h3 className="font-display text-sm font-bold text-white">{t.malReportTitle}</h3>

            <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
              {metrics.map((metric) => (
                <div
                  key={metric.label}
                  className="rounded-[4px] border border-zinc-800 bg-[#09090B] p-3"
                >
                  <p className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                    {metric.label}
                  </p>
                  <p className="mt-1 font-mono text-lg font-semibold text-white">{metric.value}</p>
                </div>
              ))}
            </div>

            {report.adjustments.length > 0 && (
              <div className="space-y-2">
                <h4 className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                  {t.malReportAdjustments}
                </h4>
                <ul className="space-y-2">
                  {report.adjustments.map((adjustment, index) => (
                    <li
                      key={`${adjustment.ruleCode}-${adjustment.malId ?? index}-${index}`}
                      className="rounded-[4px] border border-zinc-800 bg-[#09090B] px-3 py-2.5"
                    >
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded-[3px] border border-amber-500/40 bg-amber-950/30 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-amber-200">
                          {adjustment.ruleCode}
                        </span>
                        <span className="text-xs font-semibold text-white">{adjustment.title}</span>
                        {adjustment.malId && (
                          <span className="font-mono text-[10px] text-zinc-500">
                            MAL #{adjustment.malId}
                          </span>
                        )}
                      </div>
                      <p className="mt-1 text-[11px] leading-snug text-zinc-400">{adjustment.detail}</p>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {report.errors.length > 0 && (
              <div className="space-y-2">
                <h4 className="font-mono text-[10px] uppercase tracking-wider text-rose-300">
                  {t.malReportErrors}
                </h4>
                <ul className="space-y-2">
                  {report.errors.map((rowError, index) => (
                    <li
                      key={`${rowError.rowNumber}-${index}`}
                      className="rounded-[4px] border border-rose-500/40 bg-rose-950/20 px-3 py-2.5"
                    >
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-[10px] uppercase tracking-wider text-rose-300">
                          {t.malReportRow} {rowError.rowNumber}
                        </span>
                        {rowError.malId && (
                          <span className="font-mono text-[10px] text-zinc-400">
                            MAL #{rowError.malId}
                          </span>
                        )}
                        {rowError.title && (
                          <span className="text-xs font-semibold text-zinc-100">{rowError.title}</span>
                        )}
                      </div>
                      <p className="mt-1 text-[11px] leading-snug text-rose-200">{rowError.reason}</p>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </section>
        )}
      </div>
    </div>
  );
}
