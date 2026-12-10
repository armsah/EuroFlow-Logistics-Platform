import { HttpErrorResponse } from '@angular/common/http';

export interface ApiError {
  readonly message: string;
  readonly authenticationRequired: boolean;
  readonly retryable: boolean;
}

export function resolveApiError(error: unknown): ApiError {
  if (!(error instanceof HttpErrorResponse)) {
    return {
      message: 'Authentication or request initialization failed. Sign in again if required.',
      authenticationRequired: true,
      retryable: false
    };
  }

  switch (error.status) {
    case 0:
      return {
        message: 'The service is unavailable. Check your connection.',
        authenticationRequired: false,
        retryable: true
      };

    case 400:
      return {
        message: 'The submitted data is invalid.',
        authenticationRequired: false,
        retryable: false
      };

    case 401:
      return {
        message: 'Your authentication session requires renewal.',
        authenticationRequired: true,
        retryable: false
      };

    case 403:
      return {
        message: 'You do not have permission to perform this operation.',
        authenticationRequired: false,
        retryable: false
      };

    case 404:
      return {
        message: 'The requested resource was not found.',
        authenticationRequired: false,
        retryable: false
      };

    case 409:
      return {
        message: 'The operation conflicts with the current resource state.',
        authenticationRequired: false,
        retryable: false
      };

    case 429:
      return {
        message: 'Too many requests. Please try again later.',
        authenticationRequired: false,
        retryable: true
      };

    default:
      return {
        message: 'The service could not complete the request.',
        authenticationRequired: false,
        retryable: error.status >= 500
      };
  }
}
