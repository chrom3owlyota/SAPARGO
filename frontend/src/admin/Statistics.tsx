import { useState } from 'react';
import {
    ResponsiveContainer,
    LineChart,
    Line,
    BarChart,
    Bar,
    PieChart,
    Pie,
    Cell,
    XAxis,
    YAxis,
    Tooltip,
} from 'recharts';
import { locales, useLanguage } from '../i18n';
import { statisticsDate } from './statisticsDate';
import { FilterTabs } from './Workspace';
import { useSearchParams } from 'react-router';
import { Results, useAdmin } from './common';
import { State } from '../components/ui';
import './statistics.css';

type Daily = {
    day: string;
    created: number;
    completed: number;
    commission: number;
    users?: number;
    drivers?: number;
    vehicles?: number;
    cancelled?: number;
    turnover?: number;
};
type Data = {
    currency: string;
    metrics: Record<string, number>;
    daily: Daily[];
    types: { type: string; count: number }[];
};
const colors = ['#176b54', '#3366cc', '#be681b'];
const serviceColors: Record<string, string> = { CARGO: colors[0], PARCEL: colors[1], PASSENGER: colors[2] };

function StatisticsLegend({ items }: { items: { name: string; color: string }[] }) {
    return (
        <ul className="statistics-legend">
            {items.map((item) => (
                <li key={item.name}>
                    <span aria-hidden="true" style={{ backgroundColor: item.color }} />
                    {item.name}
                </li>
            ))}
        </ul>
    );
}

export function Statistics() {
    const { t, language } = useLanguage();
    const [params, setParams] = useSearchParams();
    const periods = ['today', '7d', '30d', 'all', 'custom'];
    const period = periods.includes(params.get('period') || '') ? params.get('period')! : '30d';
    const [editingDates, setEditingDates] = useState(false);
    const [start, setStart] = useState(params.get('start') || ''),
        [end, setEnd] = useState(params.get('end') || '');
    function apply(value: string) {
        const next = new URLSearchParams(params);
        next.set('period', value);
        if (value === 'custom') {
            next.set('start', start);
            next.set('end', end);
        } else {
            next.delete('start');
            next.delete('end');
        }
        setEditingDates(false);
        setParams(next, { replace: true });
    }
    const result = useAdmin<Data>('statistics', {
        period,
        ...(period === 'custom' ? { start: params.get('start') || '', end: params.get('end') || '' } : {}),
    });
    const chosen = params.get('metric') || 'users';
    const dayKey = chosen === 'commissions' ? 'commission' : chosen;
    const isMoney = (key: string) => ['turnover', 'commissions'].includes(key);
    const format = (value: number, key: string) =>
        Number(value).toLocaleString(locales[language]) +
        (isMoney(key) ? ' ' + t('statistics.currency') : '');
    const types =
        result.data?.types.filter((row) => Number.isFinite(Number(row.count)) && Number(row.count) > 0) ?? [];
    const totalOrders = types.reduce((total, row) => total + Number(row.count), 0);
    const percent = new Intl.NumberFormat(locales[language], { style: 'percent', maximumFractionDigits: 1 });
    const data = result.data;
    const hasActivity =
        !!data && (types.length > 0 || Object.values(data.metrics).some((value) => Number(value) !== 0));
    const axisFormat = new Intl.NumberFormat(locales[language], {
        notation: 'compact',
        maximumFractionDigits: 1,
    });
    const axisLabel = (value: number) => axisFormat.format(value);
    return (
        <div className="aw-statistics">
            <div className="aw-stat-column">
                <section className="sg-card integration-card statistics-filters">
                    <FilterTabs
                        label={t('statistics.period')}
                        options={periods.map((v) => [v, t('statistics.' + v)])}
                        value={editingDates ? 'custom' : period}
                        onChange={(v) => (v === 'custom' ? setEditingDates(true) : apply(v))}
                    />
                    {(editingDates || period === 'custom') && (
                        <form
                            className="aw-dates"
                            onSubmit={(e) => {
                                e.preventDefault();
                                apply('custom');
                            }}
                        >
                            <label>
                                {t('statistics.start')}
                                <input
                                    className="sg-input"
                                    required
                                    type="date"
                                    min="1970-01-01"
                                    max={end || undefined}
                                    value={start}
                                    onChange={(e) => setStart(e.target.value)}
                                />
                            </label>
                            <label>
                                {t('statistics.end')}
                                <input
                                    className="sg-input"
                                    required
                                    type="date"
                                    min={start || '1970-01-01'}
                                    value={end}
                                    onChange={(e) => setEnd(e.target.value)}
                                />
                            </label>
                            <button className="sg-btn sg-btn--outline">{t('statistics.apply')}</button>
                        </form>
                    )}
                    <details className="aw-more">
                        <summary>{t('adminWorkspace.metricInfo')}</summary>
                        <p>{t('statistics.explanation')}</p>
                    </details>
                </section>
                <Results result={result}>
                    {(data) => (
                        <>
                            <div className="statistics-metrics">
                                {Object.entries(data.metrics).map(([key, value]) => (
                                    <button
                                        key={key}
                                        type="button"
                                        className={
                                            'sg-card integration-card' + (isMoney(key) ? ' aw-money' : '')
                                        }
                                        aria-pressed={key === chosen}
                                        onClick={() => {
                                            const next = new URLSearchParams(params);
                                            next.set('metric', key);
                                            setParams(next, { replace: true });
                                        }}
                                    >
                                        <span>{t('statistics.' + key)}</span>
                                        <strong>{format(value, key)}</strong>
                                    </button>
                                ))}
                            </div>
                            {hasActivity ? (
                                <div className="statistics-charts">
                                    <section className="sg-card integration-card">
                                        <h2>{t('statistics.dynamics')}</h2>
                                        <ResponsiveContainer width="100%" height={300}>
                                            <LineChart
                                                data={data.daily}
                                                margin={{ top: 12, right: 24, bottom: 8, left: 0 }}
                                            >
                                                <XAxis
                                                    dataKey="day"
                                                    minTickGap={24}
                                                    tickFormatter={(day) => statisticsDate(day)}
                                                />
                                                <YAxis
                                                    allowDecimals={false}
                                                    width="auto"
                                                    tickFormatter={axisLabel}
                                                />
                                                <Tooltip
                                                    labelFormatter={(day) =>
                                                        statisticsDate(String(day), true)
                                                    }
                                                />
                                                <Line
                                                    dataKey="created"
                                                    name={t('statistics.created')}
                                                    stroke={colors[0]}
                                                    dot={data.daily.length === 1}
                                                />
                                                <Line
                                                    dataKey="completed"
                                                    name={t('statistics.completed')}
                                                    stroke={colors[1]}
                                                    dot={data.daily.length === 1}
                                                />
                                            </LineChart>
                                        </ResponsiveContainer>
                                        <StatisticsLegend
                                            items={[
                                                { name: t('statistics.created'), color: colors[0] },
                                                { name: t('statistics.completed'), color: colors[1] },
                                            ]}
                                        />
                                    </section>
                                    <section className="sg-card integration-card">
                                        <h2>{t('statistics.fees')}</h2>
                                        <ResponsiveContainer width="100%" height={300}>
                                            <BarChart
                                                data={data.daily}
                                                margin={{ top: 12, right: 24, bottom: 8, left: 0 }}
                                            >
                                                <XAxis
                                                    dataKey="day"
                                                    minTickGap={24}
                                                    tickFormatter={(day) => statisticsDate(day)}
                                                />
                                                <YAxis width="auto" tickFormatter={axisLabel} />
                                                <Tooltip
                                                    formatter={(value) =>
                                                        format(Number(value), 'commissions')
                                                    }
                                                    labelFormatter={(day) =>
                                                        statisticsDate(String(day), true)
                                                    }
                                                />
                                                <Bar
                                                    dataKey="commission"
                                                    name={t('statistics.commissions')}
                                                    fill={colors[0]}
                                                />
                                            </BarChart>
                                        </ResponsiveContainer>
                                        <StatisticsLegend
                                            items={[{ name: t('statistics.commissions'), color: colors[0] }]}
                                        />
                                    </section>
                                </div>
                            ) : (
                                <State state="empty" />
                            )}
                        </>
                    )}
                </Results>
            </div>
            {data && !result.isError && (
                <div className="aw-stat-column aw-stat-side">
                    {hasActivity && (
                        <section className="sg-card integration-card">
                            <h2>{t('statistics.distribution')}</h2>
                            <p className="sg-hint">{t('statistics.distributionHint')}</p>
                            {types.length ? (
                                <>
                                    <ResponsiveContainer width="100%" height={300}>
                                        <PieChart>
                                            <Pie
                                                data={types.map((row) => ({
                                                    name: t(`statistics.types.${row.type}`),
                                                    count: Number(row.count),
                                                }))}
                                                startAngle={90}
                                                endAngle={-270}
                                                outerRadius="83%"
                                                dataKey="count"
                                                nameKey="name"
                                            >
                                                {types.map((row) => (
                                                    <Cell
                                                        key={row.type}
                                                        fill={serviceColors[row.type] || '#786b60'}
                                                    />
                                                ))}
                                            </Pie>
                                            <Tooltip />
                                        </PieChart>
                                    </ResponsiveContainer>
                                    <StatisticsLegend
                                        items={types.map((row) => ({
                                            name:
                                                t('statistics.types.' + row.type) +
                                                ' · ' +
                                                Number(row.count).toLocaleString(locales[language]) +
                                                ' · ' +
                                                percent.format(row.count / totalOrders),
                                            color: serviceColors[row.type] || '#786b60',
                                        }))}
                                    />
                                </>
                            ) : (
                                <div className="statistics-chart-empty" role="status">
                                    <p>{t('statistics.noCreatedOrders')}</p>
                                </div>
                            )}
                        </section>
                    )}
                    {Object.hasOwn(data.metrics, chosen) && (
                        <section className="sg-card integration-card aw-stat-detail">
                            <h2>{t('statistics.' + chosen)}</h2>
                            <strong>{format(data.metrics[chosen], chosen)}</strong>
                            {data.daily.some((day) => Object.hasOwn(day, dayKey)) && (
                                <ResponsiveContainer width="100%" height={175}>
                                    <BarChart data={data.daily}>
                                        <XAxis
                                            dataKey="day"
                                            tickFormatter={(day) => statisticsDate(day)}
                                            minTickGap={24}
                                        />
                                        <YAxis width="auto" tickFormatter={axisLabel} />
                                        <Tooltip
                                            formatter={(value) => format(Number(value), chosen)}
                                            labelFormatter={(day) => statisticsDate(String(day), true)}
                                        />
                                        <Bar
                                            dataKey={dayKey}
                                            name={t('statistics.' + chosen)}
                                            fill="#ee883c"
                                        />
                                    </BarChart>
                                </ResponsiveContainer>
                            )}
                        </section>
                    )}
                </div>
            )}
        </div>
    );
}
