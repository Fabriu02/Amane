import { EmbedBuilder, type ChatInputCommandInteraction } from 'discord.js';
import type { BotCommandDeps } from './deps.js';
import { buildReplyOptions } from './reply.js';
import { AMANE_CRIMSON } from './shared.js';
import { resolveInteractionLang } from '../i18n/messages.js';

/**
 * `/ayuda` handler (F-BOT-005, ADR-010).
 * Works without a linked Amane account and always replies ephemerally.
 */
export async function handleAyudaCommand(
  interaction: ChatInputCommandInteraction,
  { defaultLocale }: BotCommandDeps,
): Promise<void> {
  const lang = resolveInteractionLang(interaction.locale, defaultLocale);

  const embed = new EmbedBuilder()
    .setColor(AMANE_CRIMSON)
    .setTitle(lang === 'es' ? '📖 Guía de Amane Bot' : '📖 Amane Bot Guide')
    .setDescription(
      lang === 'es'
        ? 'Gestiona tu tracker de anime, consulta fichas del catálogo e interactúa con tus amigos directamente desde Discord.'
        : 'Manage your anime tracker, check catalog entries, and interact with friends directly from Discord.',
    )
    .addFields(
      {
        name: lang === 'es' ? '🔗 Cuenta y Perfil' : '🔗 Account & Profile',
        value:
          lang === 'es'
            ? '• `/vincular codigo` — Conecta tu Discord con Amane.\n• `/perfil [usuario_discord | username_amane] [publico]` — Consulta estadísticas, favoritos y compatibilidad.'
            : '• `/vincular codigo` — Link your Discord to Amane.\n• `/perfil [usuario_discord | username_amane] [publico]` — View stats, favorites, and compatibility.',
      },
      {
        name: lang === 'es' ? '📺 Tracker y Catálogo' : '📺 Tracker & Catalog',
        value:
          lang === 'es'
            ? '• `/viendo [accion] [anime] [publico]` — Mira tus series en curso o suma `+1` episodio.\n• `/anime anime [publico]` — Ficha pública con score bayesiano, rewatch y mejor episodio (sin vincular).'
            : '• `/viendo [accion] [anime] [publico]` — View your watching anime or add `+1` episode.\n• `/anime anime [publico]` — Public entry with Bayesian score, rewatch index, and top episode (no link needed).',
      },
      {
        name: lang === 'es' ? '💌 Círculo Social y Buzón' : '💌 Social Circle & Inbox',
        value:
          lang === 'es'
            ? '• `/recomendar anime motivo [usuario_discord | username_amane]` — Envía una recomendación a un amigo.\n• `/buzon [accion] [recomendacion]` — Lista, acepta a Pendientes o descarta recomendaciones recibidas.'
            : '• `/recomendar anime motivo [usuario_discord | username_amane]` — Send a recommendation to a friend.\n• `/buzon [accion] [recomendacion]` — List, accept to Plan to Watch, or dismiss received recommendations.',
      },
      {
        name: lang === 'es' ? '✨ Descubrimiento y Novedades' : '✨ Discovery & News',
        value:
          lang === 'es'
            ? '• `/descubrir` — Sugerencias personalizadas por afinidad.\n• `/novedades [seccion]` — Secuelas seguidas, Top Comunitario y Tendencias.'
            : '• `/descubrir` — Personalized affinity suggestions.\n• `/novedades [seccion]` — Followed sequels, Community Top, and Trending.',
      },
      {
        name: lang === 'es' ? '🚀 Cómo vincular tu cuenta' : '🚀 How to link your account',
        value:
          lang === 'es'
            ? '1. Entra en **Amane Web → Ajustes → Integración con Discord**.\n2. Genera un código `AMN-XXXXXX` (válido durante **10 minutos**).\n3. Ejecuta `/vincular codigo:AMN-XXXXXX`.\n\n🔒 *Privacidad por defecto: tus respuestas son efímeras (solo visibles para ti) salvo que uses `publico: true` donde esté permitido.*'
            : '1. Open **Amane Web → Settings → Discord Integration**.\n2. Generate an `AMN-XXXXXX` code (valid for **10 minutes**).\n3. Run `/vincular codigo:AMN-XXXXXX`.\n\n🔒 *Privacy by default: replies are ephemeral (only visible to you) unless you set `publico: true` where allowed.*',
      },
    );

  await interaction.reply(buildReplyOptions({ embeds: [embed], ephemeral: true }));
}
