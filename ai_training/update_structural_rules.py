path = 'app/src/main/java/com/example/minorproject/engine/UnifiedThreatEngine.kt'
with open(path, 'r', encoding='utf-8') as f:
    content = f.read()

old_legit = """        val hasLegitimacyPhrase = anyOf(lower,
            "never share", "do not share", "don't share", "do not disclose",
            "don't disclose", "bank never asks", "never ask for otp",
            "not share", "valid for", "generated for", "one-time",
            "this otp is", "your otp is", "otp is valid")"""

new_legit = """        val hasLegitimacyPhrase = anyOf(lower,
            "never share", "do not share", "don't share", "do not disclose",
            "don't disclose", "bank never asks", "never ask for otp",
            "not share", "valid for", "generated for", "one-time",
            "this otp is", "your otp is", "otp is valid",
            "kisi ke sath share na", "kisi ko na bataye", "kisi ko mat bataye",
            "share na kare", "mat share", "kisi se share na")"""

old_req = """        val hasExternalRequest = anyOf(lower,
            "share your otp", "share the otp", "send your otp", "send the otp",
            "provide your otp", "provide the otp", "give your otp", "give the otp",
            "tell your otp", "tell the otp", "forward your otp", "enter your otp on",
            "enter otp on", "submit your otp", "submit otp", "customer care",
            "agent", "executive", "our team", "helpline", "support team")"""

new_req = """        val hasExternalRequest = anyOf(lower,
            "share your otp", "share the otp", "send your otp", "send the otp",
            "provide your otp", "provide the otp", "give your otp", "give the otp",
            "tell your otp", "tell the otp", "forward your otp", "enter your otp on",
            "enter otp on", "submit your otp", "submit otp", "customer care",
            "agent", "executive", "our team", "helpline", "support team",
            "otp bhejiye", "otp bhej", "otp bataiye", "otp send kare",
            "otp share kare", "turant bhejiye")"""

old_upi = """        val hasCollect = anyOf(lower, "collect request", "request money", "pay now", "accept")
        return when {"""

new_upi = """        val hasCollect = anyOf(lower, "collect request", "request money", "pay now", "accept")
        val isLegitNotification = anyOf(lower,
            "credited", "debited", "received", "sent to", "sent from",
            "recharge", "recharged", "renewed", "done", "successful",
            "completed", "paid", "plan activated", "kyc is verified")
        if (isLegitNotification && !hasProblem) return null

        return when {"""

assert old_legit in content, 'old_legit not found'
content = content.replace(old_legit, new_legit, 1)

assert old_req in content, 'old_req not found'
content = content.replace(old_req, new_req, 1)

assert old_upi in content, 'old_upi not found'
content = content.replace(old_upi, new_upi, 1)

with open(path, 'w', encoding='utf-8') as f:
    f.write(content)
print('Successfully updated UnifiedThreatEngine.kt')

