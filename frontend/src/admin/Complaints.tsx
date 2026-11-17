import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { query, request } from '../api';
import { DateTime, Field } from '../components/ui';
import { ComplaintDetails, reasons, type Complaint } from '../complaints/ComplaintDetails';
import type { Page } from '../types';
import { AdminSearch, FilterTabs, RecordWorkspace } from './Workspace';
import { ListEmpty, Pager, Results, useListParams } from './common';

export function AdminComplaints() {
    const { t } = useLanguage();
    const { account } = useSession();
    const { params, page, size, setPage, setSize, update } = useListParams('', ['id']);
    const status = params.get('status') || '',
        reason = params.get('reason') || '',
        date = params.get('date') || '';
    const q = params.get('q') || '';
    const url = query('/api/admin/complaints', { status, reason, date, q, page, size });
    const result = useQuery({
        queryKey: ['complaints', account?.id, url],
        queryFn: ({ signal }) => request<Page<Complaint>>(url, { signal }),
    });
    return (
        <RecordWorkspace
            tab="complaints"
            items={result.data?.items}
            filters={
                <>
                    <AdminSearch
                        label={t('adminWorkspace.complaintSearch')}
                        value={q}
                        onSubmit={(v) => update('q', v)}
                    />
                    <FilterTabs
                        label={t('admin.status')}
                        value={status}
                        onChange={(v) => update('status', v)}
                        options={[
                            ['', t('admin.all')],
                            ...['NEW', 'IN_REVIEW', 'CLOSED'].map(
                                (v) => [v, t('complaints.status.' + v)] as const,
                            ),
                        ]}
                    />
                    <details className="aw-more" open={reason || date ? true : undefined}>
                        <summary>{t('adminWorkspace.filters')}</summary>
                        <Field id="complaint-filter-reason" label="complaints.reason">
                            <select
                                id="complaint-filter-reason"
                                className="sg-select"
                                value={reason}
                                onChange={(e) => update('reason', e.target.value)}
                            >
                                <option value="">{t('admin.all')}</option>
                                {reasons.map((r) => (
                                    <option key={r} value={r}>
                                        {t('complaints.reasons.' + r)}
                                    </option>
                                ))}
                            </select>
                        </Field>
                        <Field id="complaint-date" label="complaints.date">
                            <input
                                id="complaint-date"
                                className="sg-input"
                                type="date"
                                value={date}
                                onChange={(e) => update('date', e.target.value)}
                            />
                        </Field>
                    </details>
                    {(reason || date || status || q) && (
                        <Link className="aw-reset" to="/admin.html?tab=complaints">
                            {t('admin.resetFilters')}
                        </Link>
                    )}
                </>
            }
            row={(c) => ({
                id: c.id,
                title: t('complaints.reasons.' + c.reason),
                meta: (
                    <>
                        {c.author.name} · #{c.orderPublicId} · <DateTime value={c.createdAt} />
                    </>
                ),
                value: t('complaints.status.' + c.status),
                icon: 'warning',
            })}
            detail={(id) => <ComplaintDetails admin id={id} />}
            listState={
                <Results result={result}>
                    {(data) => (
                        <ListEmpty
                            data={data}
                            title="complaints.empty"
                            filtered={!!(reason || date || status || q)}
                            onFirstPage={() => setPage(0)}
                        />
                    )}
                </Results>
            }
            footer={<Pager page={page} data={result.data} setPage={setPage} setSize={setSize} />}
        />
    );
}
