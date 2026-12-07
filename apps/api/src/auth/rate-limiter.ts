import { HttpException, HttpStatus, Inject, Injectable } from '@nestjs/common';
import { CONFIG, type AppConfig } from '../config.js';

const WINDOW_MS = 60_000;

/** Límite de intentos por minuto, en memoria (suficiente para una sola instancia de la API). */
@Injectable()
export class RateLimiter {
  private readonly hits = new Map<string, number[]>();
  readonly perMinute: number;

  constructor(@Inject(CONFIG) config: AppConfig) {
    this.perMinute = config.authAttemptsPerMinute;
  }

  check(key: string, max = this.perMinute): void {
    const now = Date.now();
    const recent = (this.hits.get(key) ?? []).filter((time) => now - time < WINDOW_MS);
    if (recent.length >= max) {
      this.hits.set(key, recent);
      throw new HttpException(
        { code: 'rate_limited', message: 'Demasiados intentos. Espera un minuto e inténtalo de nuevo.' },
        HttpStatus.TOO_MANY_REQUESTS,
      );
    }
    recent.push(now);
    this.hits.set(key, recent);
    if (this.hits.size > 10_000) this.prune(now);
  }

  private prune(now: number): void {
    for (const [key, times] of this.hits) {
      if (times.every((time) => now - time >= WINDOW_MS)) this.hits.delete(key);
    }
  }
}
