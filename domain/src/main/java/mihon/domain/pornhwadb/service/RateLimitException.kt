package mihon.domain.pornhwadb.service

import java.io.IOException
import kotlin.time.Duration

/** Pornhwa Database takes no more requests until [retryAfter] passed. */
class RateLimitException(val retryAfter: Duration) : IOException("Rate limited for $retryAfter")
