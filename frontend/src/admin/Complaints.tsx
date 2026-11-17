import { DateFilter } from './DateFilter';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { query, request } from '../api';
import { DateTime } from '../components/ui';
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
                    <FilterTabs
                        caption
                        label={t('complaints.reason')}
                        value={reason}
                        onChange={(v) => update('reason', v)}
                        options={[
                            ['', t('admin.all')],
                            ...reasons.map((v) => [v, t('complaints.reasons.' + v)] as const),
                        ]}
                    />
                    <DateFilter
                        label={t('complaints.date')}
                        start={date}
                        onChange={(v) => update('date', v)}
                    />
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
