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
import { Results, useAdmin } from './common';
import { State } from '../components/ui';
import './statistics.css';

type Daily = { day: string; created: number; completed: number; commission: number };
type Data = {
    currency: string;
    metrics: Record<string, number>;
    daily: Daily[];
    types: { type: string; count: number }[];
};
const colors = ['#176b54', '#3366cc', '#be681b'];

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
    const [period, setPeriod] = useState('30d');
    const [start, setStart] = useState('');
    const [end, setEnd] = useState('');
    const [custom, setCustom] = useState({ start: '', end: '' });
    const result = useAdmin<Data>('statistics', { period, ...(period === 'custom' ? custom : {}) });
    const types =
        result.data?.types.filter((row) => Number.isFinite(Number(row.count)) && Number(row.count) > 0) ?? [];
    return (
        <>
            <form
                className="sg-card integration-card statistics-filters"
                onSubmit={(event) => {
                    event.preventDefault();
                    setCustom({ start, end });
                    setPeriod('custom');
                }}
            >
                <label>
                    {t('statistics.period')}{' '}
                    <select
                        className="sg-select"
                        value={period}
                        onChange={(event) => {
                            if (event.target.value !== 'custom') setPeriod(event.target.value);
                        }}
                    >
                        {['today', '7d', '30d', 'all'].map((value) => (
                            <option key={value} value={value}>
                                {t(`statistics.${value}`)}
                            </option>
                        ))}
                        {period === 'custom' && <option value="custom">{t('statistics.custom')}</option>}
                    </select>
                </label>
                <label>
                    {t('statistics.start')}{' '}
                    <input
                        className="sg-input"
                        type="date"
                        required
                        value={start}
                        onChange={(e) => setStart(e.target.value)}
                    />
                </label>
                <label>
                    {t('statistics.end')}{' '}
                    <input
                        className="sg-input"
                        type="date"
                        required
                        min={start}
                        value={end}
                        onChange={(e) => setEnd(e.target.value)}
                    />
                </label>
                <button className="sg-btn sg-btn--outline">{t('statistics.apply')}</button>
            </form>
            <p>{t('statistics.explanation')}</p>
            <Results result={result}>
                {(data) => (
                    <>
                        <div className="statistics-metrics">
                            {Object.entries(data.metrics).map(([key, value]) => (
                                <article className="sg-card integration-card" key={key}>
                                    <h2>{t(`statistics.${key}`)}</h2>
                                    <strong>
                                        {Number(value).toLocaleString(locales[language])}{' '}
                                        {['turnover', 'commissions'].includes(key)
                                            ? t('statistics.currency')
                                            : ''}
                                    </strong>
                                </article>
                            ))}
                        </div>
                        {!types.length &&
                        !data.daily.some(
                            (row) => Number(row.created) || Number(row.completed) || Number(row.commission),
                        ) ? (
                            <State state="empty" />
                        ) : (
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
                                            <YAxis allowDecimals={false} width={48} />
                                            <Tooltip
                                                labelFormatter={(day) => statisticsDate(String(day), true)}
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
                                                        dataKey="count"
                                                        nameKey="name"
                                                    >
                                                        {types.map((row, index) => (
                                                            <Cell
                                                                key={row.type}
                                                                fill={colors[index % colors.length]}
                                                            />
                                                        ))}
                                                    </Pie>
                                                    <Tooltip />
                                                </PieChart>
                                            </ResponsiveContainer>
                                            <StatisticsLegend
                                                items={types.map((row, index) => ({
                                                    name: t(`statistics.types.${row.type}`),
                                                    color: colors[index % colors.length],
                                                }))}
                                            />
                                        </>
                                    ) : (
                                        <div className="statistics-chart-empty" role="status">
                                            <p>{t('statistics.noCreatedOrders')}</p>
                                        </div>
                                    )}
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
                                            <YAxis width={48} />
                                            <Tooltip
                                                labelFormatter={(day) => statisticsDate(String(day), true)}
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
                        )}
                    </>
                )}
            </Results>
        </>
    );
}
