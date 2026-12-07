import {
  ConflictException,
  ForbiddenException,
  Inject,
  Injectable,
  UnauthorizedException,
} from '@nestjs/common';
import { randomUUID } from 'node:crypto';
import { CONFIG, type AppConfig } from '../config.js';
import { DatabaseService, type Queryable } from '../database.service.js';
import { PasswordService } from './password.service.js';
import { REFRESH_TOKEN_DAYS, TokenService } from './token.service.js';

export type Client = 'web' | 'mobile';
export interface PublicUser {
  id: string;
  email: string;
}
export interface Session {
  user: PublicUser;
  client: Client;
  accessToken: string;
  refreshToken: string;
}

// Si un token ya rotado se vuelve a presentar dentro de este plazo, se asume una carrera
// entre dos pestañas y solo se rechaza. Pasado el plazo se asume robo y se cierra toda la sesión.
const REUSE_GRACE_MS = 10_000;

interface RefreshRow {
  id: string;
  user_id: string;
  family_id: string;
  client: Client;
  expires_at: Date;
  used_at: Date | null;
  revoked_at: Date | null;
}

const invalidSession = () =>
  new UnauthorizedException({ code: 'invalid_session', message: 'La sesión no es válida. Inicia sesión de nuevo.' });

@Injectable()
export class AuthService {
  constructor(
    private readonly database: DatabaseService,
    private readonly passwords: PasswordService,
    private readonly tokens: TokenService,
    @Inject(CONFIG) private readonly config: AppConfig,
  ) {}

  async register(email: string, password: string, client: Client): Promise<Session> {
    if (!this.config.allowRegistration) {
      throw new ForbiddenException({ code: 'registration_disabled', message: 'El registro está desactivado.' });
    }
    const passwordHash = await this.passwords.hash(password);
    try {
      return await this.database.transaction(async (db) => {
        const { rows } = await db.query<PublicUser>(
          'INSERT INTO users (email, password_hash) VALUES ($1, $2) RETURNING id, email',
          [email, passwordHash],
        );
        return this.issue(db, rows[0], client, randomUUID());
      });
    } catch (error) {
      if ((error as { code?: string }).code === '23505') {
        throw new ConflictException({ code: 'email_in_use', message: 'Ese correo ya está registrado.' });
      }
      throw error;
    }
  }

  async login(email: string, password: string, client: Client): Promise<Session> {
    const { rows } = await this.database.query<PublicUser & { password_hash: string }>(
      'SELECT id, email, password_hash FROM users WHERE email = $1',
      [email],
    );
    const found = rows[0];
    const valid = found ? await this.passwords.verify(found.password_hash, password) : false;
    if (!found) await this.passwords.verifyAgainstDummy(password);
    if (!found || !valid) {
      throw new UnauthorizedException({ code: 'invalid_credentials', message: 'Correo o contraseña incorrectos.' });
    }
    return this.database.transaction((db) =>
      this.issue(db, { id: found.id, email: found.email }, client, randomUUID()),
    );
  }

  /** Cambia un refresh token por uno nuevo; el anterior queda inutilizable. */
  async refresh(token: string): Promise<Session> {
    const hash = this.tokens.hashRefreshToken(token);
    const outcome = await this.database.transaction(async (db) => {
      const { rows } = await db.query<RefreshRow>('SELECT * FROM refresh_tokens WHERE token_hash = $1 FOR UPDATE', [hash]);
      const row = rows[0];
      if (!row || row.revoked_at || row.expires_at.getTime() < Date.now()) return { ok: false as const };
      if (row.used_at) {
        if (Date.now() - row.used_at.getTime() > REUSE_GRACE_MS) {
          await db.query('UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = $1 AND revoked_at IS NULL', [
            row.family_id,
          ]);
        }
        return { ok: false as const };
      }
      await db.query('UPDATE refresh_tokens SET used_at = now() WHERE id = $1', [row.id]);
      const user = await db.query<PublicUser>('SELECT id, email FROM users WHERE id = $1', [row.user_id]);
      return { ok: true as const, session: await this.issue(db, user.rows[0], row.client, row.family_id) };
    });
    // El rechazo se lanza fuera de la transacción para que la revocación de la familia quede guardada.
    if (!outcome.ok) throw invalidSession();
    return outcome.session;
  }

  /** Cierra la sesión del token dado (y de todos los que salieron de él). No falla si ya estaba cerrada. */
  async logout(token: string): Promise<void> {
    await this.database.query(
      `UPDATE refresh_tokens SET revoked_at = now()
       WHERE revoked_at IS NULL
         AND family_id = (SELECT family_id FROM refresh_tokens WHERE token_hash = $1)`,
      [this.tokens.hashRefreshToken(token)],
    );
  }

  async me(userId: string): Promise<PublicUser> {
    const { rows } = await this.database.query<PublicUser>('SELECT id, email FROM users WHERE id = $1', [userId]);
    if (!rows[0]) throw invalidSession();
    return rows[0];
  }

  private async issue(db: Queryable, user: PublicUser, client: Client, familyId: string): Promise<Session> {
    const refreshToken = this.tokens.newRefreshToken();
    await db.query(
      `INSERT INTO refresh_tokens (user_id, family_id, token_hash, client, expires_at)
       VALUES ($1, $2, $3, $4, now() + make_interval(days => $5))`,
      [user.id, familyId, this.tokens.hashRefreshToken(refreshToken), client, REFRESH_TOKEN_DAYS],
    );
    return { user, client, accessToken: await this.tokens.signAccessToken(user.id), refreshToken };
  }
}
