package ke.apa.api.preauth;

import ke.apa.api.common.NotFoundException;

public class PreauthRequestNotFoundException extends NotFoundException {

    public PreauthRequestNotFoundException(long id) {
        super("Pre-authorization request " + id + " not found");
    }
}
