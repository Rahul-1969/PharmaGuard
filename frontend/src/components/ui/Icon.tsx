import React from 'react';

export type IconName = 
    | 'camera' 
    | 'search' 
    | 'lock' 
    | 'clock' 
    | 'link' 
    | 'package' 
    | 'truck' 
    | 'warning' 
    | 'success' 
    | 'error' 
    | 'shield' 
    | 'factory' 
    | 'pill'
    | 'info';

interface IconProps extends React.SVGProps<SVGSVGElement> {
    name: IconName;
    size?: number | string;
}

const icons: Record<IconName, React.ReactNode> = {
    camera: (
        <path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3zM12 17a4 4 0 1 1 0-8 4 4 0 0 1 0 8z" />
    ),
    search: (
        <path d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z" />
    ),
    lock: (
        <path d="M12 17a2 2 0 1 0 0-4 2 2 0 0 0 0 4zm7-6v9a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2zm-2 0V9a5 5 0 0 0-10 0v2" />
    ),
    clock: (
        <path d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z" />
    ),
    link: (
        <path d="M13.828 10.172a4 4 0 00-5.656 0l-4 4a4 4 0 105.656 5.656l1.102-1.101m-.758-4.899a4 4 0 005.656 0l4-4a4 4 0 00-5.656-5.656l-1.1 1.1" />
    ),
    package: (
        <path d="M21 16V8a2 2 0 00-1-1.73l-7-4a2 2 0 00-2 0l-7 4A2 2 0 003 8v8a2 2 0 001 1.73l7 4a2 2 0 002 0l7-4A2 2 0 0021 16zM3.27 6.96L12 12.01l8.73-5.05M12 22.08V12" />
    ),
    truck: (
        <path d="M5 17a2 2 0 104 0m-4 0a2 2 0 114 0m6 0a2 2 0 104 0m-4 0a2 2 0 114 0M5 17H3v-9a2 2 0 012-2h8v11h-2m6 0h-2m2 0v-4h3l2.5 3.5V17h-2M15 8h4.5l3 4H15V8z" />
    ),
    warning: (
        <path d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z" />
    ),
    success: (
        <path d="M5 13l4 4L19 7" />
    ),
    error: (
        <path d="M6 18L18 6M6 6l12 12" />
    ),
    shield: (
        <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z" />
    ),
    factory: (
        <path d="M2 20h20M4 20V8l6-4v4l6-4v4l6-4v12" />
    ),
    pill: (
        <path d="M14.5 4.5l5 5a6.36 6.36 0 1 1-9 9l-5-5a6.36 6.36 0 1 1 9-9zM10.5 8.5l5 5" />
    ),
    info: (
        <path d="M12 12v4m0 4h.01M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16z" />
    )
};

export const Icon: React.FC<IconProps> = ({ name, size = 24, color = "currentColor", style, ...props }) => {
    return (
        <svg
            xmlns="http://www.w3.org/2000/svg"
            width={size}
            height={size}
            viewBox="0 0 24 24"
            fill="none"
            stroke={color}
            strokeWidth="2"
            strokeLinecap="round"
            strokeLinejoin="round"
            style={{ display: 'inline-block', verticalAlign: 'middle', ...style }}
            {...props}
        >
            {icons[name]}
        </svg>
    );
};
