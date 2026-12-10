# EuroFlow Authentication

## Identity provider

Microsoft Entra ID with a single-tenant SPA registration
and a shared backend resource API registration.

## Protocol

- OAuth 2.0 Authorization Code Flow with PKCE
- OpenID Connect
- Microsoft Authentication Library (MSAL Browser)
- Session-storage token cache
- Silent access-token acquisition
- Interactive permission acquisition

## Local configuration

Copy auth-config.example.json to public/auth-config.json.

Populate the tenant ID, SPA client ID and API client ID.

Register http://localhost:4200 as a SPA redirect URI.

No frontend client secret is required or permitted.

## Delegated permissions

- Orders.Read.Delegated
- Orders.Write.Delegated
- Inventory.Read.Delegated
- Inventory.Write.Delegated
- Shipments.Read.Delegated
- Shipments.Write.Delegated

Administrator consent is required.

## Authorization

Angular route guards enforce authentication.

The HTTP interceptor requests module-specific delegated
permissions and attaches access tokens only to recognized
same-origin API destinations.

Spring Security remains responsible for validating token
signatures, issuer, audience, expiration, tenant identity
and API permissions.

Frontend authorization policies are not a security boundary.

The current backend accepts application roles OR delegated
scopes. Delegated scopes alone do not provide granular
per-user role restrictions.

## Deployment

Supply auth-config.json through environment-specific
deployment configuration.

Production deployments require HTTPS and registered
production redirect URIs.

## Security considerations

- Never log access tokens or authorization codes.
- Never store client secrets in frontend configuration.
- Review npm transitive dependency overrides regularly.
- Restrict tenant-wide consent to trusted applications.
- Implement feature-level permission recovery and error
  handling during operational API integration.
