import { Body, Controller, Get, HttpCode, Inject, Post, Req, Res, UseGuards } from '@nestjs/common';
import type { Request, Response } from 'express';
import { z } from 'zod';
import { parse } from '../common/validate.js';
import { CONFIG, type AppConfig } from '../config.js';
import { AuthGuard, CurrentUserId } from './auth.guard.js';
import { AuthService, type Session } from './auth.service.js';
import { clearRefreshCookie, readCookie, REFRESH_COOKIE, refreshCookie } from './cookies.js';
import { RateLimiter } from './rate-limiter.js';

const credentialsSchema = z.strictObject({
  email: z.string().trim().toLowerCase().pipe(z.email().max(254)),
  password: z.string().min(10).max(128),
  client: z.enum(['web', 'mobile']).default('web'),
});

const tokenSchema = z.object({ refreshToken: z.string().min(1).max(200).optional() });

@Controller('auth')
export class AuthController {
  constructor(
    private readonly auth: AuthService,
    private readonly limiter: RateLimiter,
    @Inject(CONFIG) private readonly config: AppConfig,
  ) {}

  @Post('register')
  async register(@Body() body: unknown, @Req() req: Request, @Res({ passthrough: true }) res: Response) {
    this.limiter.check(`register:${req.ip}`);
    const { email, password, client } = parse(credentialsSchema, body);
    return this.reply(res, await this.auth.register(email, password, client));
  }

  @Post('login')
  @HttpCode(200)
  async login(@Body() body: unknown, @Req() req: Request, @Res({ passthrough: true }) res: Response) {
    this.limiter.check(`login:${req.ip}`);
    const { email, password, client } = parse(credentialsSchema, body);
    return this.reply(res, await this.auth.login(email, password, client));
  }

  /** Web: el token viaja en una cookie HttpOnly. Móvil: en el cuerpo de la petición. */
  @Post('refresh')
  @HttpCode(200)
  async refresh(@Body() body: unknown, @Req() req: Request, @Res({ passthrough: true }) res: Response) {
    this.limiter.check(`refresh:${req.ip}`, this.limiter.perMinute * 6);
    const token = this.presentedToken(body, req);
    if (!token) {
      res.setHeader('Set-Cookie', clearRefreshCookie(this.config.production));
      return this.auth.refresh(''); // lanza invalid_session
    }
    try {
      return this.reply(res, await this.auth.refresh(token));
    } catch (error) {
      res.setHeader('Set-Cookie', clearRefreshCookie(this.config.production));
      throw error;
    }
  }

  @Post('logout')
  @HttpCode(204)
  async logout(@Body() body: unknown, @Req() req: Request, @Res({ passthrough: true }) res: Response) {
    const token = this.presentedToken(body, req);
    if (token) await this.auth.logout(token);
    res.setHeader('Set-Cookie', clearRefreshCookie(this.config.production));
  }

  @Get('me')
  @UseGuards(AuthGuard)
  async me(@CurrentUserId() userId: string) {
    return { user: await this.auth.me(userId) };
  }

  private presentedToken(body: unknown, req: Request): string | undefined {
    return parse(tokenSchema, body).refreshToken ?? readCookie(req.headers.cookie, REFRESH_COOKIE);
  }

  private reply(res: Response, session: Session) {
    if (session.client === 'web') {
      res.setHeader('Set-Cookie', refreshCookie(session.refreshToken, this.config.production));
      return { user: session.user, accessToken: session.accessToken };
    }
    return { user: session.user, accessToken: session.accessToken, refreshToken: session.refreshToken };
  }
}
