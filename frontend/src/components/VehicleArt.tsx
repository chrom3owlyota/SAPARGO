import { useId } from 'react';
import type { VehicleType } from '../types';

export function VehicleArt({ type = 'CAR', className = '' }: { type?: VehicleType; className?: string }) {
    const id = useId().replace(/:/g, '');
    const cargo = ['PORTER', 'GAZELLE', 'TRUCK'].includes(type);
    const van = type === 'MINIVAN';
    return (
        <svg className={`vehicle-art ${className}`} viewBox="0 0 160 80" aria-hidden="true" focusable="false">
            <defs>
                <linearGradient id={`${id}-body`} x1="0" y1="0" x2="0.3" y2="1">
                    <stop stopColor="#faf8f5" />
                    <stop offset=".55" stopColor="#c9ccc9" />
                    <stop offset="1" stopColor="#7b8582" />
                </linearGradient>
                <linearGradient id={`${id}-glass`} x2=".7" y2="1">
                    <stop stopColor="#728586" />
                    <stop offset="1" stopColor="#303d40" />
                </linearGradient>
            </defs>
            <ellipse cx="81" cy="67" rx="66" ry="5" fill="#172b2a" opacity=".09" />
            {cargo ? (
                <>
                    <path
                        d="M16 23q0-5 5-5h76v37H16Z"
                        fill={`url(#${id}-body)`}
                        stroke="#9ca6a2"
                        strokeWidth="1.2"
                    />
                    <path
                        d="M99 32h20q5 0 8 5l14 17v9H98Z"
                        fill={`url(#${id}-body)`}
                        stroke="#778380"
                        strokeWidth="1.2"
                    />
                    <path d="M104 36h13q3 0 5 4l8 11h-26Z" fill={`url(#${id}-glass)`} />
                    <path d="M20 56h117v7H20Z" fill="#626e69" />
                    <path d="M108 55h7" stroke="#44534c" strokeWidth="2" strokeLinecap="round" />
                    <path d="M136 53h6v5h-6Z" fill="#fff0c9" />
                </>
            ) : (
                <>
                    <path
                        d={
                            van
                                ? 'M13 53 22 28q2-5 9-5h65q7 0 13 7l18 18 16 5v10H12Z'
                                : 'M12 53 37 46l20-18q5-5 12-5h28q8 0 14 7l16 18 17 5v10H12Z'
                        }
                        fill={`url(#${id}-body)`}
                        stroke="#909c96"
                        strokeWidth="1.2"
                    />
                    <path
                        d={
                            van
                                ? 'M28 29h43v18H21Zm48 0h20q5 0 9 5l12 13H76Z'
                                : 'M61 30q3-3 8-3h9v19H43Zm22-3h13q5 0 10 6l11 13H83Z'
                        }
                        fill={`url(#${id}-glass)`}
                    />
                    <path d="M17 56h124M80 49v11" fill="none" stroke="#9ba6a0" strokeWidth="1" />
                    <path d="M84 51h6" stroke="#56665d" strokeWidth="2" strokeLinecap="round" />
                    <path d="m132 51 10 3v4h-10Z" fill="#fff3d3" />
                    <path d="M13 53h6v6h-6Z" fill="#bf7268" />
                </>
            )}
            {[39, 119].map((x) => (
                <g key={x}>
                    <circle cx={x} cy="62" r="10" fill="#34413c" />
                    <circle cx={x} cy="62" r="6" fill="#c4cbc6" />
                    <circle cx={x} cy="62" r="2" fill="#65776b" />
                    <path d={`M${x - 4} 58l8 8m0-8-8 8`} stroke="#87978d" strokeWidth="1" />
                </g>
            ))}
        </svg>
    );
}
