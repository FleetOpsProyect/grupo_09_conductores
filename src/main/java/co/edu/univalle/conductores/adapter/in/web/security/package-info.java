/**
 * Autenticación de las peticiones entrantes: validación local del JWT de Cognito (segundo candado detrás del
 * authorizer de API Gateway) y respuestas 401/503 en el formato de error común.
 */
package co.edu.univalle.conductores.adapter.in.web.security;
