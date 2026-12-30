import { MessageFlags, type InteractionReplyOptions } from 'discord.js';

export interface ReplyContentOptions {
  content?: string;
  embeds?: InteractionReplyOptions['embeds'];
  ephemeral: boolean;
}

/**
 * Builds interaction reply options using the non-deprecated `flags: MessageFlags.Ephemeral`
 * API from discord.js v14.18+ (ADR-010 ephemeral privacy rules).
 */
export function buildReplyOptions({
  content,
  embeds,
  ephemeral,
}: ReplyContentOptions): InteractionReplyOptions {
  const options: InteractionReplyOptions = {};
  if (content !== undefined) {
    options.content = content;
  }
  if (embeds !== undefined) {
    options.embeds = embeds;
  }
  if (ephemeral) {
    options.flags = MessageFlags.Ephemeral;
  }
  return options;
}

export function truncateContent(text: string, maxLength = 1900): string {
  if (text.length <= maxLength) {
    return text;
  }
  return `${text.slice(0, Math.max(0, maxLength - 1))}…`;
}

export function truncateChoiceName(name: string, maxLength = 100): string {
  if (name.length <= maxLength) {
    return name;
  }
  return `${name.slice(0, Math.max(0, maxLength - 1))}…`;
}
