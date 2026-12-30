import type { AmaneApiClient } from '../api/amaneApiClient.js';
import type { BotLang } from '../i18n/messages.js';

export interface BotCommandDeps {
  apiClient: AmaneApiClient;
  defaultLocale: BotLang;
}
