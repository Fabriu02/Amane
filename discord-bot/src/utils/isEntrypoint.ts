import path from 'node:path';
import { pathToFileURL } from 'node:url';

/**
 * Detects whether the current ESM module is the process entrypoint.
 */
export function isEntrypoint(metaUrl: string, argv1: string | undefined = process.argv[1]): boolean {
  if (!argv1) {
    return false;
  }
  try {
    return pathToFileURL(path.resolve(argv1)).href === metaUrl;
  } catch {
    return false;
  }
}
