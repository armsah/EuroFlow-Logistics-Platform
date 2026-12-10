import { inject } from '@angular/core';
import { HttpInterceptorFn } from '@angular/common/http';
import { defer, switchMap } from 'rxjs';

import { AuthService } from '../auth/auth.service';

import {
  resolveApiPermission
} from '../auth/api-permission.resolver';

export const authInterceptor: HttpInterceptorFn =
  (request, next) => {
    const permission = resolveApiPermission(
      request.url,
      request.method,
      window.location.origin
    );

    if (!permission) {
      return next(request);
    }

    const auth = inject(AuthService);

    return defer(
      () => auth.acquireAccessToken(permission)
    ).pipe(
      switchMap(token =>
        next(
          request.clone({
            setHeaders: {
              Authorization: `Bearer ${token}`
            }
          })
        )
      )
    );
  };
