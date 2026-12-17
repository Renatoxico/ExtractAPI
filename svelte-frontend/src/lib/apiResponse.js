/**
 * Reads an API response that should be JSON. Some failures come back as plain text or HTML
 * (a refused CORS request answers "Invalid CORS request", a proxy error answers an HTML page).
 * Calling response.json() on those throws a SyntaxError, which Safari words as
 * "The string did not match the expected pattern." and the user would see that text.
 */
export async function readJson(response) {
  try {
    return await response.json()
  } catch {
    return null
  }
}

/** Error for a failed response, using the server's own message only when it sent JSON. */
export function responseError(response, json, fallbackMessage) {
  const err = new Error(json?.message ?? failureMessage(response.status, fallbackMessage))
  err.errorCode = json?.errorCode ?? `HTTP_${response.status}`
  err.details = json?.details ?? null
  return err
}

/** Error for a 2xx answer that is not JSON. */
export function unexpectedResponseError(response) {
  const err = new Error('O servidor respondeu de um jeito inesperado. Tente de novo.')
  err.errorCode = `UNEXPECTED_RESPONSE_${response.status}`
  err.details = null
  return err
}

function failureMessage(status, fallbackMessage) {
  if (status === 403) return 'O servidor recusou o pedido (erro 403). Tente de novo ou entre novamente.'
  if (status === 413) return 'O arquivo é grande demais para o servidor.'
  if (status >= 500) return `O servidor está com problemas agora (erro ${status}). Tente de novo em instantes.`
  return `${fallbackMessage} (erro ${status})`
}
