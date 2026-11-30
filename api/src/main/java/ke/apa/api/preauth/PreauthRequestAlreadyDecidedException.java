package ke.apa.api.preauth;

import ke.apa.api.common.ConflictException;

/** Thrown when approving or declining a request that has already been decided. */
public class PreauthRequestAlreadyDecidedException extends ConflictException {

    public PreauthRequestAlreadyDecidedException(PreauthStatus current) {
        super("Request is already " + current + " and can't change");
    }
}
