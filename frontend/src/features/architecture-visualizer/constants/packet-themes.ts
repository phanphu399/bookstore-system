import type { PacketType } from '../types/visualizer.types.ts'

export interface NodePacketTheme {
  rim: string
  beam: string
  border: string
  glow: string
  text: string
  iconBox: string
  handle: string
  badge: string
}

export const NODE_PACKET_THEMES: Record<PacketType, NodePacketTheme> = {
  http: {
    rim: 'via-sky-400',
    beam: 'via-sky-500/15',
    border: 'border-sky-500/80',
    glow: 'shadow-[0_4px_24px_rgba(56,189,248,0.22)] ring-1 ring-sky-500/40',
    text: 'text-sky-300',
    iconBox: 'border-sky-500/50 bg-sky-500/15 text-sky-300',
    handle: '!bg-sky-400 ring-1 ring-sky-400/50',
    badge: 'bg-sky-500/15 text-sky-300 border-sky-500/30',
  },
  auth: {
    rim: 'via-amber-400',
    beam: 'via-amber-500/15',
    border: 'border-amber-500/80',
    glow: 'shadow-[0_4px_24px_rgba(245,158,11,0.22)] ring-1 ring-amber-500/40',
    text: 'text-amber-300',
    iconBox: 'border-amber-500/50 bg-amber-500/15 text-amber-300',
    handle: '!bg-amber-400 ring-1 ring-amber-400/50',
    badge: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
  },
  jpa: {
    rim: 'via-emerald-400',
    beam: 'via-emerald-500/15',
    border: 'border-emerald-500/80',
    glow: 'shadow-[0_4px_24px_rgba(16,185,129,0.22)] ring-1 ring-emerald-500/40',
    text: 'text-emerald-300',
    iconBox: 'border-emerald-500/50 bg-emerald-500/15 text-emerald-300',
    handle: '!bg-emerald-400 ring-1 ring-emerald-400/50',
    badge: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30',
  },
  vector: {
    rim: 'via-teal-400',
    beam: 'via-teal-500/15',
    border: 'border-teal-500/80',
    glow: 'shadow-[0_4px_24px_rgba(20,184,166,0.22)] ring-1 ring-teal-500/40',
    text: 'text-teal-300',
    iconBox: 'border-teal-500/50 bg-teal-500/15 text-teal-300',
    handle: '!bg-teal-400 ring-1 ring-teal-400/50',
    badge: 'bg-teal-500/15 text-teal-300 border-teal-500/30',
  },
  llm: {
    rim: 'via-fuchsia-400',
    beam: 'via-fuchsia-500/15',
    border: 'border-fuchsia-500/80',
    glow: 'shadow-[0_4px_24px_rgba(217,70,239,0.25)] ring-1 ring-fuchsia-500/40',
    text: 'text-fuchsia-300',
    iconBox: 'border-fuchsia-500/50 bg-fuchsia-500/15 text-fuchsia-300',
    handle: '!bg-fuchsia-400 ring-1 ring-fuchsia-400/50',
    badge: 'bg-fuchsia-500/15 text-fuchsia-300 border-fuchsia-500/30',
  },
  event: {
    rim: 'via-indigo-400',
    beam: 'via-indigo-500/15',
    border: 'border-indigo-500/80',
    glow: 'shadow-[0_4px_24px_rgba(99,102,241,0.22)] ring-1 ring-indigo-500/40',
    text: 'text-indigo-300',
    iconBox: 'border-indigo-500/50 bg-indigo-500/15 text-indigo-300',
    handle: '!bg-indigo-400 ring-1 ring-indigo-400/50',
    badge: 'bg-indigo-500/15 text-indigo-300 border-indigo-500/30',
  },
  response: {
    rim: 'via-green-400',
    beam: 'via-green-500/15',
    border: 'border-green-500/80',
    glow: 'shadow-[0_4px_24px_rgba(34,197,94,0.22)] ring-1 ring-green-500/40',
    text: 'text-green-300',
    iconBox: 'border-green-500/50 bg-green-500/15 text-green-300',
    handle: '!bg-green-400 ring-1 ring-green-400/50',
    badge: 'bg-green-500/15 text-green-300 border-green-500/30',
  },
}

export const DEFAULT_NODE_THEME = NODE_PACKET_THEMES.event

export const PACKET_COLORS: Record<
  PacketType,
  { stroke: string; glow: string; fill: string; bg: string; text: string }
> = {
  http: {
    stroke: '#0284c7', // Sky-600
    glow: 'rgba(2, 132, 199, 0.45)',
    fill: '#38bdf8', // Sky-400
    bg: 'rgba(7, 24, 48, 0.95)',
    text: '#7dd3fc',
  },
  auth: {
    stroke: '#d97706', // Amber-600
    glow: 'rgba(217, 119, 6, 0.45)',
    fill: '#fbbf24', // Amber-400
    bg: 'rgba(45, 26, 6, 0.95)',
    text: '#fde68a',
  },
  jpa: {
    stroke: '#059669', // Emerald-600
    glow: 'rgba(5, 150, 105, 0.45)',
    fill: '#34d399', // Emerald-400
    bg: 'rgba(6, 44, 30, 0.95)',
    text: '#a7f3d0',
  },
  vector: {
    stroke: '#0d9488', // Teal-600
    glow: 'rgba(13, 148, 136, 0.45)',
    fill: '#2dd4bf', // Teal-400
    bg: 'rgba(6, 44, 40, 0.95)',
    text: '#99f6e4',
  },
  llm: {
    stroke: '#c026d3', // Fuchsia-600
    glow: 'rgba(192, 38, 211, 0.45)',
    fill: '#e879f9', // Fuchsia-400
    bg: 'rgba(44, 6, 44, 0.95)',
    text: '#f5d0fe',
  },
  event: {
    stroke: '#4f46e5', // Indigo-600
    glow: 'rgba(79, 70, 229, 0.45)',
    fill: '#818cf8', // Indigo-400
    bg: 'rgba(15, 12, 48, 0.95)',
    text: '#c7d2fe',
  },
  response: {
    stroke: '#16a34a', // Green-600
    glow: 'rgba(22, 163, 74, 0.45)',
    fill: '#4ade80', // Green-400
    bg: 'rgba(6, 40, 16, 0.95)',
    text: '#bbf7d0',
  },
}
