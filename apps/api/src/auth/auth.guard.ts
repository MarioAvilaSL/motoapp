import { CanActivate, createParamDecorator, ExecutionContext, Injectable, UnauthorizedException } from '@nestjs/common';
import type { Request } from 'express';
import { TokenService } from './token.service.js';

type AuthedRequest = Request & { userId?: string };

@Injectable()
export class AuthGuard implements CanActivate {
  constructor(private readonly tokens: TokenService) {}

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const request = context.switchToHttp().getRequest<AuthedRequest>();
    const header = request.headers.authorization ?? '';
    const token = header.startsWith('Bearer ') ? header.slice(7) : '';
    const userId = token ? await this.tokens.verifyAccessToken(token) : null;
    if (!userId) {
      throw new UnauthorizedException({ code: 'unauthorized', message: 'Debes iniciar sesión.' });
    }
    request.userId = userId;
    return true;
  }
}

/** Id del usuario autenticado; solo disponible en rutas protegidas por AuthGuard. */
export const CurrentUserId = createParamDecorator(
  (_data: unknown, context: ExecutionContext): string => context.switchToHttp().getRequest<AuthedRequest>().userId!,
);
