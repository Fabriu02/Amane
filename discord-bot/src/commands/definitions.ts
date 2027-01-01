import { SlashCommandBuilder, type SlashCommandOptionsOnlyBuilder } from 'discord.js';

export type SlashCommandDefinition = SlashCommandBuilder | SlashCommandOptionsOnlyBuilder;

/**
 * Slash command definitions for the official Amane Discord bot (F-BOT-001..004, ADR-010).
 * All commands are localized in Spanish (default) and English (en-US).
 */
export function buildSlashCommands(): SlashCommandDefinition[] {
  const vincular = new SlashCommandBuilder()
    .setName('vincular')
    .setDescription('Vincula tu cuenta de Discord con tu perfil de Amane usando un código efímero')
    .setDescriptionLocalizations({
      'en-US': 'Link your Discord account to your Amane profile using an ephemeral code',
    })
    .addStringOption((option) =>
      option
        .setName('codigo')
        .setDescription('Código generado en Amane Web (Ajustes → Integración con Discord)')
        .setDescriptionLocalizations({
          'en-US': 'Code generated in Amane Web (Settings → Discord Integration)',
        })
        .setRequired(true)
        .setMinLength(6)
        .setMaxLength(16),
    );

  const viendo = new SlashCommandBuilder()
    .setName('viendo')
    .setDescription('Consulta tus animes en curso o suma +1 episodio (respuesta privada por defecto)')
    .setDescriptionLocalizations({
      'en-US': 'View your currently watching anime or add +1 episode (private reply by default)',
    })
    .addStringOption((option) =>
      option
        .setName('accion')
        .setDescription('Ver tus animes en curso o sumar +1 episodio')
        .setDescriptionLocalizations({
          'en-US': 'View your watching anime or add +1 episode',
        })
        .setRequired(false)
        .addChoices(
          { name: 'Ver mis series en curso', value: 'ver' },
          { name: 'Sumar +1 episodio', value: 'sumar' },
        ),
    )
    .addStringOption((option) =>
      option
        .setName('anime')
        .setDescription('Anime a actualizar (selecciónalo del autocompletado)')
        .setDescriptionLocalizations({
          'en-US': 'Anime to update (pick it from autocomplete)',
        })
        .setRequired(false)
        .setAutocomplete(true)
        .setMaxLength(100),
    )
    .addBooleanOption((option) =>
      option
        .setName('publico')
        .setDescription('Mostrar la respuesta en el canal (solo si tu lista es PUBLIC)')
        .setDescriptionLocalizations({
          'en-US': 'Show the reply in the channel (only if your list is PUBLIC)',
        })
        .setRequired(false),
    );

  const recomendar = new SlashCommandBuilder()
    .setName('recomendar')
    .setDescription('Recomienda un anime a un amigo de Amane desde Discord')
    .setDescriptionLocalizations({
      'en-US': 'Recommend an anime to an Amane friend from Discord',
    })
    .addStringOption((option) =>
      option
        .setName('anime')
        .setDescription('Anime que quieres recomendar (autocompletado)')
        .setDescriptionLocalizations({
          'en-US': 'Anime you want to recommend (autocomplete)',
        })
        .setRequired(true)
        .setAutocomplete(true)
        .setMaxLength(100),
    )
    .addStringOption((option) =>
      option
        .setName('motivo')
        .setDescription('Motivo de la recomendación (entre 10 y 280 caracteres)')
        .setDescriptionLocalizations({
          'en-US': 'Reason for the recommendation (between 10 and 280 characters)',
        })
        .setRequired(true)
        .setMinLength(10)
        .setMaxLength(280),
    )
    .addUserOption((option) =>
      option
        .setName('usuario_discord')
        .setDescription('Miembro de Discord que también vinculó su cuenta de Amane')
        .setDescriptionLocalizations({
          'en-US': 'Discord member who also linked their Amane account',
        })
        .setRequired(false),
    )
    .addStringOption((option) =>
      option
        .setName('username_amane')
        .setDescription('Nombre de usuario en Amane del destinatario')
        .setDescriptionLocalizations({
          'en-US': 'Amane username of the recipient',
        })
        .setRequired(false)
        .setMinLength(3)
        .setMaxLength(20),
    )
    .addBooleanOption((option) =>
      option
        .setName('confirmar_abandonado')
        .setDescription('Confirmar el envío aunque tu amigo haya abandonado (DROPPED) la obra')
        .setDescriptionLocalizations({
          'en-US': 'Confirm sending even if your friend dropped (DROPPED) the anime',
        })
        .setRequired(false),
    );

  const novedades = new SlashCommandBuilder()
    .setName('novedades')
    .setDescription('Consulta secuelas de tus obras seguidas, el Top Comunitario o Tendencias')
    .setDescriptionLocalizations({
      'en-US': 'Check sequels of your followed anime, the Community Top or Trending anime',
    })
    .addStringOption((option) =>
      option
        .setName('seccion')
        .setDescription('Sección de novedades a consultar')
        .setDescriptionLocalizations({
          'en-US': 'News section to check',
        })
        .setRequired(false)
        .addChoices(
          { name: 'Secuelas de mis animes', value: 'secuelas' },
          { name: 'Top Comunitario de Amane', value: 'top' },
          { name: 'Tendencias actuales', value: 'tendencias' },
        ),
    );

  const ayuda = new SlashCommandBuilder()
    .setName('ayuda')
    .setNameLocalizations({ 'en-US': 'help' })
    .setDescription('Muestra la guía rápida de comandos y cómo vincular tu cuenta de Amane')
    .setDescriptionLocalizations({
      'en-US': 'Show the quick command guide and how to link your Amane account',
    });

  const perfil = new SlashCommandBuilder()
    .setName('perfil')
    .setNameLocalizations({ 'en-US': 'profile' })
    .setDescription('Consulta tu perfil de Amane o el de un amigo (estadísticas, favoritos y compatibilidad)')
    .setDescriptionLocalizations({
      'en-US': 'View your Amane profile or a friend’s profile (stats, favorites, and compatibility)',
    })
    .addUserOption((option) =>
      option
        .setName('usuario_discord')
        .setDescription('Miembro de Discord que vinculó su cuenta de Amane')
        .setDescriptionLocalizations({
          'en-US': 'Discord member who linked their Amane account',
        })
        .setRequired(false),
    )
    .addStringOption((option) =>
      option
        .setName('username_amane')
        .setDescription('Nombre de usuario en Amane')
        .setDescriptionLocalizations({
          'en-US': 'Amane username',
        })
        .setRequired(false)
        .setMinLength(3)
        .setMaxLength(20),
    )
    .addBooleanOption((option) =>
      option
        .setName('publico')
        .setDescription('Mostrar tu perfil en el canal (solo si tu lista es PUBLIC)')
        .setDescriptionLocalizations({
          'en-US': 'Show your profile in the channel (only if your list is PUBLIC)',
        })
        .setRequired(false),
    );

  const anime = new SlashCommandBuilder()
    .setName('anime')
    .setNameLocalizations({ 'en-US': 'anime' })
    .setDescription('Consulta la ficha pública de un anime (puntuación, rewatch y mejor episodio)')
    .setDescriptionLocalizations({
      'en-US': 'View a public anime entry (score, rewatch index, and top episode)',
    })
    .addStringOption((option) =>
      option
        .setName('anime')
        .setDescription('Título del anime a consultar (autocompletado)')
        .setDescriptionLocalizations({
          'en-US': 'Anime title to look up (autocomplete)',
        })
        .setRequired(true)
        .setAutocomplete(true)
        .setMaxLength(100),
    )
    .addBooleanOption((option) =>
      option
        .setName('publico')
        .setDescription('Mostrar la ficha públicamente en el canal')
        .setDescriptionLocalizations({
          'en-US': 'Show the anime entry publicly in the channel',
        })
        .setRequired(false),
    );

  const buzon = new SlashCommandBuilder()
    .setName('buzon')
    .setNameLocalizations({ 'en-US': 'inbox' })
    .setDescription('Revisa, acepta o descarta recomendaciones recibidas en tu buzón')
    .setDescriptionLocalizations({
      'en-US': 'View, accept, or dismiss recommendations in your inbox',
    })
    .addStringOption((option) =>
      option
        .setName('accion')
        .setDescription('Acción a realizar en tu buzón de recomendaciones')
        .setDescriptionLocalizations({
          'en-US': 'Action to perform on your recommendation inbox',
        })
        .setRequired(false)
        .addChoices(
          {
            name: 'Ver pendientes',
            name_localizations: { 'en-US': 'View pending' },
            value: 'listar',
          },
          {
            name: 'Aceptar a Pendientes',
            name_localizations: { 'en-US': 'Accept to Plan to Watch' },
            value: 'aceptar',
          },
          {
            name: 'Descartar',
            name_localizations: { 'en-US': 'Dismiss' },
            value: 'descartar',
          },
        ),
    )
    .addStringOption((option) =>
      option
        .setName('recomendacion')
        .setDescription('Recomendación pendiente sobre la cual actuar (autocompletado)')
        .setDescriptionLocalizations({
          'en-US': 'Pending recommendation to act on (autocomplete)',
        })
        .setRequired(false)
        .setAutocomplete(true)
        .setMaxLength(100),
    );

  const descubrir = new SlashCommandBuilder()
    .setName('descubrir')
    .setNameLocalizations({ 'en-US': 'discover' })
    .setDescription('Descubre animes personalizados según tu afinidad y gustos en Amane')
    .setDescriptionLocalizations({
      'en-US': 'Discover personalized anime based on your Amane affinity and tastes',
    });

  return [vincular, viendo, recomendar, novedades, ayuda, perfil, anime, buzon, descubrir];
}
