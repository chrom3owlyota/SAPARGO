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
                                ? 'M27 72 34 38q2-9 14-9h92q12 0 19 10l23 28 25 7q10 3 10 13v9H25q-6 0-6-7v-9q0-6 8-8Z'
                                : 'M24 73 48 66l22-25q6-7 17-7h47q12 0 21 9l24 24 27 7q11 3 11 13v9H25q-6 0-6-7v-8q0-6 5-8Z'
                        }
                        fill={`url(#${id}-body)`}
                        stroke="#9eafb3"
                        strokeWidth=".8"
                    />
                    <path
                        d={
                            van
                                ? 'M43 36h41v29H36Zm47 0h30v29H90Zm36 0h13q8 0 14 8l17 21h-44Z'
                                : 'M82 41h24v24H58l19-21q2-3 5-3Zm30 0h21q8 0 15 7l17 17h-53Z'
                        }
                        fill={`url(#${id}-glass)`}
                    />
                    <path
                        d={van ? 'M44 38h94q7 0 11 6' : 'M82 43h49q7 0 12 5'}
                        fill="none"
                        stroke="#cee1e4"
                        strokeWidth="2"
                        opacity=".7"
                    />
                    <path
                        d="m178 69 26 7q8 3 9 7l-32-4-153 2"
                        fill="none"
                        stroke="#fffefa"
                        strokeWidth="3"
                        opacity=".8"
                    />
                    <path d="M26 89h186v5H26Z" fill="#738992" opacity=".5" />
                    <path d="M106 69v21m58-21 6 21" stroke="#a4b4ba" strokeWidth="1" />
                    <path d="M93 73h7m49 0h7" stroke="#607985" strokeWidth="2.5" strokeLinecap="round" />
                    <path d="m199 76 13 5v5h-15Z" fill="#fff3d2" stroke="#c3b999" strokeWidth=".5" />
                    <path d="M22 77h9v7h-9Z" fill="#cd7e69" />
                    <path d="M199 90h13" stroke="#455d67" strokeWidth="3" strokeLinecap="round" />
                    <path d="m164 64 9 3q4 2 2 5l-10-1Z" fill="#d5dfe1" stroke="#8da2aa" strokeWidth=".7" />
                    <path d="M42 96a17 17 0 0 1 34 0m84 0a17 17 0 0 1 34 0" fill="#435862" />
                </>
            )}
            {[
                { x: cargo ? 69 : 59, y: 96 },
                { x: 177, y: cargo ? 94 : 96 },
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
