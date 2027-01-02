const PROJECT_ID = "texno-telekom";
const STATE_PATH = "app_notifications_push_state/latest";

function b64url(input) {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : new Uint8Array(input);
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function pemToArrayBuffer(pem) {
  const body = pem.replace(/-----BEGIN PRIVATE KEY-----/g, "").replace(/-----END PRIVATE KEY-----/g, "").replace(/\s/g, "");
  const binary = atob(body);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

async function googleAccessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  }));
  const unsigned = header + "." + claim;
  const key = await crypto.subtle.importKey(
    "pkcs8", pemToArrayBuffer(serviceAccount.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const assertion = unsigned + "." + b64url(signature);
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  const data = await response.json();
  if (!response.ok) throw new Error("Google OAuth failed: " + JSON.stringify(data));
  return data.access_token;
}

async function firestoreRequest(path, token, options = {}) {
  const response = await fetch("https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents/" + path, {
    ...options,
    headers: { authorization: "Bearer " + token, "content-type": "application/json", ...(options.headers || {}) }
  });
  const text = await response.text();
  if (!response.ok) throw new Error("Firestore " + response.status + ": " + text);
  return text ? JSON.parse(text) : {};
}

function fromValue(value) {
  if (!value) return "";
  if (value.stringValue !== undefined) return value.stringValue;
  if (value.timestampValue !== undefined) return value.timestampValue;
  return "";
}

async function verifyFirebaseIdToken(idToken) {
  const parts = idToken.split(".");
  if (parts.length !== 3) throw new Error("Invalid Firebase ID token");
  const header = JSON.parse(atob(parts[0].replace(/-/g, "+").replace(/_/g, "/")));
  const claims = JSON.parse(atob(parts[1].replace(/-/g, "+").replace(/_/g, "/")));
  if (!header.kid || claims.aud !== PROJECT_ID || claims.iss !== "https://securetoken.google.com/" + PROJECT_ID ||
      !claims.sub || claims.sub.length > 128 || claims.exp <= Math.floor(Date.now() / 1000)) {
    throw new Error("Invalid Firebase ID token claims");
  }
  const jwksResponse = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
  if (!jwksResponse.ok) throw new Error("Could not load Firebase signing keys");
  const jwks = await jwksResponse.json();
  const jwk = jwks.keys.find(key => key.kid === header.kid);
  if (!jwk) throw new Error("Unknown Firebase signing key");
  const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  const signature = Uint8Array.from(atob(parts[2].replace(/-/g, "+").replace(/_/g, "/")), c => c.charCodeAt(0));
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, signature, new TextEncoder().encode(parts[0] + "." + parts[1]));
  if (!valid) throw new Error("Invalid Firebase ID token signature");
  return claims;
}


async function syncLatestAppRelease(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT secret");
  const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const token = await googleAccessToken(serviceAccount);
  const response = await fetch("https://api.github.com/repos/aqsinkerimov2025-arch/TEXNO-TELEKOM/releases/latest", {
    headers: { "accept": "application/vnd.github+json", "user-agent": "TEXNO-TELEKOM-release-sync" }
  });
  if (response.status === 404) return { synced: false, reason: "no_release" };
  const release = await response.json();
  if (!response.ok) throw new Error("GitHub release lookup failed: " + JSON.stringify(release));
  const tag = String(release.tag_name || "").slice(0, 120);
  if (!tag) return { synced: false, reason: "missing_tag" };
  const documentId = tag.replace(/[^A-Za-z0-9_-]/g, "_");
  const documentPath = "app_notifications/auto_release_" + documentId;
  const title = "TEXNO-TELEKOM tətbiqi yeniləndi";
  const body = "Tətbiqin yeni versiyası (" + tag + ") yayımlandı. Yeniliklər və təkmilləşdirmələr tətbiqə əlavə edildi. Ən son versiyadan istifadə etmək üçün tətbiqi yeniləyin.";
  let alreadyExists = false;
  try {
    await firestoreRequest(documentPath, token);
    alreadyExists = true;
  } catch (error) {
    if (!String(error).includes("404")) throw error;
  }
  const fields = {
    title: { stringValue: title },
    body: { stringValue: body },
    type: { stringValue: "app_version" },
    version: { stringValue: tag },
    release_tag: { stringValue: tag }
  };
  if (!alreadyExists) fields.created_at = { timestampValue: new Date().toISOString() };
  await firestoreRequest(documentPath, token, {
    method: "PATCH",
    body: JSON.stringify({ fields })
  });
  return { synced: !alreadyExists, localized: true, tag };
}

async function runPush(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT secret");
  const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const token = await googleAccessToken(serviceAccount);
  let state;
  try {
    state = await firestoreRequest(STATE_PATH, token);
  } catch (error) {
    if (!String(error).includes("404")) throw error;
    const now = new Date().toISOString();
    await firestoreRequest(STATE_PATH, token, {
      method: "PATCH",
      body: JSON.stringify({ fields: { last_sent_at: { timestampValue: now } } })
    });
    return { initialized: true, sent: 0 };
  }

  const lastSent = fromValue(state.fields?.last_sent_at);
  const query = {
    structuredQuery: {
      from: [{ collectionId: "app_notifications" }],
      where: { fieldFilter: {
        field: { fieldPath: "created_at" },
        op: "GREATER_THAN",
        value: { timestampValue: lastSent }
      }},
      orderBy: [{ field: { fieldPath: "created_at" }, direction: "ASCENDING" }],
      limit: 100
    }
  };
  const response = await fetch("https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents:runQuery", {
    method: "POST",
    headers: { authorization: "Bearer " + token, "content-type": "application/json" },
    body: JSON.stringify(query)
  });
  const rows = await response.json();
  if (!response.ok) throw new Error("Firestore query failed: " + JSON.stringify(rows));
  const docs = rows.map(row => row.document).filter(Boolean);
  if (!docs.length) return { initialized: false, sent: 0 };

  let latest = lastSent;
  let sent = 0;
  for (const doc of docs) {
    const fields = doc.fields || {};
    const title = fromValue(fields.title) || "TEXNO-TELEKOM yeniliyi";
    const body = fromValue(fields.body) || "Yeni proqram və ya oyun əlavə edildi.";
    const created = fromValue(fields.created_at);
    const message = {
      message: {
        topic: "texno_updates",
        data: { title, body, type: fromValue(fields.type) || "update", content_type: fromValue(fields.content_type) || fromValue(fields.type) || "program", program_id: fromValue(fields.program_id) || "" },
        android: { priority: "HIGH", ttl: "2419200s" }
      }
    };
    const fcm = await fetch("https://fcm.googleapis.com/v1/projects/" + PROJECT_ID + "/messages:send", {
      method: "POST",
      headers: { authorization: "Bearer " + token, "content-type": "application/json" },
      body: JSON.stringify(message)
    });
    const result = await fcm.json();
    if (!fcm.ok) throw new Error("FCM send failed: " + JSON.stringify(result));
    latest = created || latest;
    sent++;
  }

  await firestoreRequest(STATE_PATH, token, {
    method: "PATCH",
    body: JSON.stringify({ fields: { last_sent_at: { timestampValue: latest } } })
  });
  return { initialized: false, sent };
}




function firestoreNumber(value) {
  if (!value) return 0;
  return Number(value.integerValue ?? value.doubleValue ?? 0);
}

function walletDocument(uid, balance, lastDailyDate = "") {
  return {
    name: "projects/" + PROJECT_ID + "/databases/(default)/documents/jeton_wallets/" + uid,
    fields: {
      uid: { stringValue: uid },
      balance: { integerValue: String(balance) },
      last_daily_date: { stringValue: lastDailyDate },
      updated_at: { timestampValue: new Date().toISOString() }
    }
  };
}

async function beginFirestoreTransaction(accessToken) {
  const response = await fetch("https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents:beginTransaction", {
    method: "POST",
    headers: { authorization: "Bearer " + accessToken, "content-type": "application/json" },
    body: JSON.stringify({ options: { readWrite: {} } })
  });
  const data = await response.json();
  if (!response.ok || !data.transaction) throw new Error("Could not begin wallet transaction");
  return data.transaction;
}

async function readWalletInTransaction(uid, transaction, accessToken) {
  const url = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID +
    "/databases/(default)/documents/jeton_wallets/" + encodeURIComponent(uid) +
    "?transaction=" + encodeURIComponent(transaction);
  const response = await fetch(url, { headers: { authorization: "Bearer " + accessToken } });
  if (response.status === 404) return null;
  const data = await response.json();
  if (!response.ok) throw new Error("Could not read wallet: " + JSON.stringify(data));
  return data;
}

async function commitWalletWrites(transaction, writes, accessToken) {
  const response = await fetch("https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents:commit", {
    method: "POST",
    headers: { authorization: "Bearer " + accessToken, "content-type": "application/json" },
    body: JSON.stringify({ transaction, writes })
  });
  const data = await response.json();
  if (!response.ok) throw new Error("Wallet transaction failed: " + JSON.stringify(data));
  return data;
}

function walletWrite(uid, balance, lastDailyDate, existing) {
  const update = walletDocument(uid, balance, lastDailyDate);
  return {
    update,
    currentDocument: existing?.updateTime ? { updateTime: existing.updateTime } : { exists: false }
  };
}

async function handleJetonAction(env, claims, payload) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT secret");
  const uid = claims.sub;
  if (!uid || uid.length > 128) throw new Error("Invalid user");
  const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const accessToken = await googleAccessToken(serviceAccount);

  if (payload.action === "jeton_balance") {
    const transaction = await beginFirestoreTransaction(accessToken);
    const wallet = await readWalletInTransaction(uid, transaction, accessToken);
    // A read-only transaction is safely ended by committing no writes.
    await commitWalletWrites(transaction, [], accessToken);
    return { balance: firestoreNumber(wallet?.fields?.balance), dailyReward: 50 };
  }

  if (payload.action === "jeton_claim_daily") {
    const today = new Date().toISOString().slice(0, 10);
    const transaction = await beginFirestoreTransaction(accessToken);
    const wallet = await readWalletInTransaction(uid, transaction, accessToken);
    const fields = wallet?.fields || {};
    const lastDate = fromValue(fields.last_daily_date);
    if (lastDate === today) {
      await commitWalletWrites(transaction, [], accessToken);
      return { claimed: false, balance: firestoreNumber(fields.balance), message: "Gündəlik 50 jeton artıq götürülüb." };
    }
    const balance = firestoreNumber(fields.balance) + 50;
    const write = walletWrite(uid, balance, today, wallet);
    await commitWalletWrites(transaction, [write], accessToken);
    return { claimed: true, balance, added: 50, message: "50 pulsuz jeton balansınıza əlavə edildi." };
  }

  if (payload.action === "jeton_send_gift") {
    const recipientUid = typeof payload.recipientUid === "string" ? payload.recipientUid.trim() : "";
    const giftId = typeof payload.giftId === "string" ? payload.giftId : "";
    const giftPrices = { heart: 10, rose: 25, rocket: 100, crown: 500 };
    const cost = giftPrices[giftId];
    if (!recipientUid || recipientUid.length > 128 || recipientUid === uid || !cost) {
      throw new Error("Invalid recipient or gift");
    }
    const transaction = await beginFirestoreTransaction(accessToken);
    const sender = await readWalletInTransaction(uid, transaction, accessToken);
    const recipient = await readWalletInTransaction(recipientUid, transaction, accessToken);
    const senderBalance = firestoreNumber(sender?.fields?.balance);
    if (senderBalance < cost) {
      await commitWalletWrites(transaction, [], accessToken);
      return { sent: false, balance: senderBalance, message: "Jeton balansı kifayət etmir." };
    }
    const recipientBalance = firestoreNumber(recipient?.fields?.balance);
    const writes = [
      walletWrite(uid, senderBalance - cost, fromValue(sender?.fields?.last_daily_date), sender),
      walletWrite(recipientUid, recipientBalance + cost, fromValue(recipient?.fields?.last_daily_date), recipient)
    ];
    await commitWalletWrites(transaction, writes, accessToken);
    return { sent: true, balance: senderBalance - cost, recipientBalance: recipientBalance + cost, spent: cost };
  }
  throw new Error("Unknown jeton action");
}

async function notifyAdminOfPhoneInfoReview(env, claims, reviewId) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT secret");
  const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const accessToken = await googleAccessToken(serviceAccount);
  const review = await firestoreRequest("phone_info_reviews/" + encodeURIComponent(reviewId), accessToken);
  const fields = review.fields || {};
  const reviewerUid = fromValue(fields.uid);
  if (!reviewerUid || reviewerUid !== claims.sub) throw new Error("Review does not belong to the authenticated user");
  const adminTokenDoc = await firestoreRequest("admin_push_tokens/FflCErahavNIb8ZXsvHIyrxZYZH3", accessToken);
  const adminToken = fromValue(adminTokenDoc.fields?.token);
  if (!adminToken) return { sent: false, reason: "admin_token_not_registered" };
  const nickname = (fromValue(fields.nickname) || "İstifadəçi").slice(0, 40);
  const infoTitle = (fromValue(fields.info_title) || "TEXNO-MƏLUMAT paylaşımına").slice(0, 80);
  const message = {
    message: {
      token: adminToken,
      notification: {
        title: "TEXNO-TELEKOM • Yeni TEXNO-MƏLUMAT rəyi",
        body: nickname + " — " + infoTitle + " məlumatına yeni rəy yazdı."
      },
      data: {
        type: "phone_info_review",
        content_type: "phone_info_review",
        info_id: fromValue(fields.info_id) || "",
        review_id: reviewId
      },
      android: {
        priority: "HIGH",
        notification: { channel_id: "texno_updates", sound: "default" }
      }
    }
  };
  const response = await fetch("https://fcm.googleapis.com/v1/projects/" + PROJECT_ID + "/messages:send", {
    method: "POST",
    headers: { authorization: "Bearer " + accessToken, "content-type": "application/json" },
    body: JSON.stringify(message)
  });
  const result = await response.json();
  if (!response.ok) throw new Error("TEXNO-MƏLUMAT review notification failed: " + JSON.stringify(result));
  return { sent: true };
}

async function notifyAdminOfProgramReview(env, claims, reviewId) {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error("Missing FIREBASE_SERVICE_ACCOUNT secret");
  const serviceAccount = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT);
  const accessToken = await googleAccessToken(serviceAccount);

  const review = await firestoreRequest("program_reviews/" + encodeURIComponent(reviewId), accessToken);
  const fields = review.fields || {};
  const reviewerUid = fromValue(fields.uid);
  if (!reviewerUid || reviewerUid !== claims.sub) {
    throw new Error("Review does not belong to the authenticated user");
  }

  const adminTokenDoc = await firestoreRequest(
    "admin_push_tokens/FflCErahavNIb8ZXsvHIyrxZYZH3",
    accessToken
  );
  const adminToken = fromValue(adminTokenDoc.fields?.token);
  if (!adminToken) return { sent: false, reason: "admin_token_not_registered" };

  const nickname = (fromValue(fields.nickname) || "İstifadəçi").slice(0, 40);
  const programName = (fromValue(fields.program_name) || "proqrama").slice(0, 80);
  const message = {
    message: {
      token: adminToken,
      notification: {
        title: "TEXNO-TELEKOM • Yeni proqram rəyi",
        body: nickname + " — " + programName + " proqramına yeni rəy yazdı."
      },
      data: {
        type: "program_review",
        content_type: "program_review",
        open_program_reviews: "true",
        review_id: reviewId,
        program_id: fromValue(fields.program_id) || ""
      },
      android: {
        priority: "HIGH",
        notification: { channel_id: "texno_updates", sound: "default" }
      }
    }
  };
  const response = await fetch(
    "https://fcm.googleapis.com/v1/projects/" + PROJECT_ID + "/messages:send",
    {
      method: "POST",
      headers: { authorization: "Bearer " + accessToken, "content-type": "application/json" },
      body: JSON.stringify(message)
    }
  );
  const result = await response.json();
  if (!response.ok) throw new Error("Review notification send failed: " + JSON.stringify(result));
  return { sent: true };
}

export default {
  async fetch(request, env, ctx) {
    if (request.method === "GET") {
      return new Response("TEXNO-TELEKOM push worker is running.", { headers: { "content-type": "text/plain; charset=utf-8" } });
    }
    if (request.method !== "POST") return new Response("Method not allowed", { status: 405 });
    try {
      const payload = await request.json();
      if (typeof payload.idToken !== "string") return new Response("Unauthorized", { status: 401 });
      const claims = await verifyFirebaseIdToken(payload.idToken);
      if (typeof payload.action === "string" && payload.action.startsWith("jeton_")) {
        const result = await handleJetonAction(env, claims, payload);
        return Response.json({ ok: true, ...result });
      }
      if (payload.action === "notify_phone_info_review") {
        const reviewId = typeof payload.reviewId === "string" ? payload.reviewId.trim() : "";
        if (!reviewId || reviewId.length > 128) return Response.json({ ok: false, error: "Invalid review ID" }, { status: 400 });
        const result = await notifyAdminOfPhoneInfoReview(env, claims, reviewId);
        return Response.json({ ok: true, ...result });
      }
      if (payload.action === "notify_program_review") {
        const reviewId = typeof payload.reviewId === "string" ? payload.reviewId.trim() : "";
        if (!reviewId || reviewId.length > 128) return Response.json({ ok: false, error: "Invalid review ID" }, { status: 400 });
        const result = await notifyAdminOfProgramReview(env, claims, reviewId);
        return Response.json({ ok: true, ...result });
      }
      const releaseSync = await syncLatestAppRelease(env);
      const result = await runPush(env);
      result.releaseSync = releaseSync;
      return Response.json({ ok: true, ...result });
    } catch (error) {
      return Response.json({ ok: false, error: String(error) }, { status: 500 });
    }
  },
  async scheduled(_event, env, ctx) {
    ctx.waitUntil((async () => {
      await syncLatestAppRelease(env);
      await runPush(env);
    })());
  }
};
