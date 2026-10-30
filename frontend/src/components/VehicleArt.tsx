import { useId } from 'react';
import type { VehicleType } from '../types';

export function VehicleArt({ type = 'CAR', className = '' }: { type?: VehicleType; className?: string }) {
    const id = useId().replace(/:/g, '');
    const cargo = ['PORTER', 'GAZELLE', 'TRUCK'].includes(type);
    const van = type === 'MINIVAN';
    return (
        <svg
            className={`vehicle-art ${className}`}
            viewBox="0 0 240 120"
            aria-hidden="true"
            focusable="false"
        >
            <defs>
                <linearGradient id={`${id}-body`} x1="0" y1="0" x2="0.25" y2="1">
                    <stop stopColor="#fffdf8" />
                    <stop offset=".55" stopColor="#e0e5e3" />
                    <stop offset="1" stopColor="#8f9c9d" />
                </linearGradient>
                <linearGradient id={`${id}-front`} x1="0" y1="0" x2="1" y2="1">
                    <stop stopColor="#f5f3ed" />
                    <stop offset="1" stopColor="#bac6c8" />
                </linearGradient>
                <linearGradient id={`${id}-glass`} x1="0" y1="0" x2="1" y2="1">
                    <stop stopColor="#87abb8" />
                    <stop offset="1" stopColor="#273d4c" />
                </linearGradient>
                <radialGradient id={`${id}-shadow`}>
                    <stop stopColor="#3b4b50" stopOpacity=".2" />
                    <stop offset="1" stopColor="#3b4b50" stopOpacity="0" />
                </radialGradient>
            </defs>
            <ellipse cx="123" cy="103" rx="108" ry="12" fill={`url(#${id}-shadow)`} />
            {cargo ? (
                <>
                    <path d="m22 34 91-17 38 16-91 18Z" fill="#f5f0e7" />
                    <path d="M22 34v45l38 14V51Z" fill="#c1c9c9" />
                    <path d="m60 51 91-18v45L60 96Z" fill={`url(#${id}-body)`} />
                    <path d="m148 46 26-5 24 20 19 12v21l-65 12-15-23Z" fill={`url(#${id}-body)`} />
                    <path d="m174 41 21 8 23 25-20-13Z" fill="#f4f4ef" />
                    <path d="m198 61 20 13v20l-22 7Z" fill={`url(#${id}-front)`} />
                    <path d="m154 51 18-4 17 15-36 7Z" fill={`url(#${id}-glass)`} />
                    <path d="m179 49 13 4 15 17-12-8Z" fill="#496c7a" />
                    <path d="m64 59 77-15m-77 24 77-15m-77 24 77-15" stroke="#b6c1c1" strokeWidth="1.5" />
                    <path d="m157 76 10-2" stroke="#6c7e83" strokeWidth="2.5" strokeLinecap="round" />
                    <path d="m202 79 12-3v6l-12 3Z" fill="#fff2c6" />
                    <path d="m201 90 12-3" stroke="#687c82" strokeWidth="3" />
                </>
            ) : (
                <>
                    <path
                        d={
                            van
                                ? 'm23 62 10-28 83-14 43 14 36 32 26 10v18L61 107 20 90Z'
                                : 'm22 70 38-17 31-28 43-7 37 15 22 26 27 15v20L61 107 20 90Z'
                        }
                        fill={`url(#${id}-body)`}
                    />
                    <path d={van ? 'm33 34 83-14 43 14-85 17Z' : 'm91 25 43-7 37 15-55 12Z'} fill="#fcfbf5" />
                    <path
                        d={van ? 'm79 54 77-15 29 27-102 18Z' : 'm118 48 50-10 22 25-87 16Z'}
                        fill={`url(#${id}-glass)`}
                    />
                    <path d={van ? 'm39 40 30 13 4 29-44-16Z' : 'm88 32 22 15-17 31-28-20Z'} fill="#628794" />
                    <path d={van ? 'm117 47 2 30' : 'm143 44 11 25'} stroke="#d6e1e0" strokeWidth="4" />
                    <path d="m193 66 27 12-39 12-92-2 12-10Z" fill="#f4f6f1" />
                    <path d="m181 90 39-12v16l-40 12Z" fill={`url(#${id}-front)`} />
                    <path d="m25 80 34 13 112-17" stroke="#87999f" strokeWidth="1.5" fill="none" />
                    <path d="m99 87 2 11m42-18 2 11" stroke="#a2b0b2" strokeWidth="1.2" />
                    <path
                        d="m105 87 10-2m34-5 9-2"
                        stroke="#71878c"
                        strokeWidth="2.4"
                        strokeLinecap="round"
                    />
                    <path d="m185 90 11-3v5l-11 3Zm22-7 11-3v5l-11 3Z" fill="#fff1c2" />
                    <path d="m196 94 13-4v4l-13 4Z" fill="#586d75" />
                    <path d="m24 76 10 4v6l-10-4Z" fill="#d78670" />
                    <path d="m94 76-7-5 9-3 6 6Z" fill="#dee6e3" />
                </>
            )}
            {[
                { x: 69, y: 96 },
                { x: 177, y: 94 },
            ].map(({ x, y }) => (
                <g key={x} transform={`translate(${x} ${y}) rotate(-8)`}>
                    <ellipse rx="12" ry="15" fill="#263740" />
                    <ellipse cx="2" rx="8" ry="10.5" fill="#bcc9ce" />
                    <ellipse cx="2" rx="4" ry="6" fill="#657e89" />
                    <path d="M2-9V9m-6-13 12 8m-12 0 12-8" stroke="#e0e8e8" strokeWidth="1.6" />
                    <ellipse cx="2" rx="2" ry="2.5" fill="#8399a2" />
                </g>
            ))}
        </svg>
    );
}
