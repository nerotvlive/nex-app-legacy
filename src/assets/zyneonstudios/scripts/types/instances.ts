import {api} from '@/api';

export interface InstanceResource {
    background?: string;
    icon?: string;
    logo?: string;
    thumbnail?: string;
}

export interface InstanceVersions {
    fabric?: string;
    forge?: string;
    neoforge?: string;
    quilt?: string;
    minecraft: string;
}

export interface InstanceMeta {
    description: string;
    download: string;
    isEditable: boolean;
    isHidden: boolean;
    forceUpdates: boolean;
    id: string;
    location: string;
    origin: string;
    tags: string[];
    forgeType?: string;
}

export interface InstanceInfo {
    author: string;
    authors: string[];
    description: string;
    name: string;
    summary: string;
    version: string;
}

export interface LaunchStatus {
    state: 'ready' | 'starting' | 'running' | 'failed';
    message: string;
}

export interface InstanceSettings {
    fullscreen: boolean;
    width: number;
    height: number;
    memory: number;
    jvmArgs: string[];
    envArgs: string[];
    environment: Record<string, string>;
    javaVersion: string;
}

export interface InstanceDetails {
    path: string;
    about: string;
    recommendedJava: string;
    settings: InstanceSettings;
    defaults: InstanceSettings;
    overrides: (keyof InstanceSettings)[];
    contents: { name: string; author: string; path: string; version: string }[];
    servers: { name: string; address: string }[];
}

export interface InstanceWrapper {
    key: string;
    status: LaunchStatus;
    instance: {
        info: InstanceInfo;
        meta: InstanceMeta;
        resources: InstanceResource;
        versions: InstanceVersions;
    };
    scheme: string;
}

export async function fetchInstances(refresh = false): Promise<InstanceWrapper[]> {
    const data = await api<{values: InstanceWrapper[]}>(`/api/instances?refresh=${refresh}`);
    return data.values;
}

export function launchInstance(item: InstanceWrapper): Promise<LaunchStatus> {
    return api(`/api/instances/${item.key}/launch`, { method: 'POST' });
}

export function isBusy(item: InstanceWrapper) {
    return item.status.state === 'starting' || item.status.state === 'running';
}

export function launchLabel(item: InstanceWrapper) {
    if (item.status.state === 'starting') return 'Starting…';
    if (item.status.state === 'running') return 'Running';
    return 'Launch';
}

export function matchesInstance(item: InstanceWrapper, query: string) {
    const {info, versions, meta} = item.instance;
    const search = query.trim().toLowerCase();
    return [info.name, info.summary, info.description, info.version, ...Object.values(versions), ...(meta.tags || [])]
        .some(value => typeof value === 'string' && value.toLowerCase().includes(search));
}
