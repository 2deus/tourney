package com.dongseo.server_hello.demo;

import com.dongseo.server_hello.Exception.ConflictException;
import com.dongseo.server_hello.Exception.NotFoundException;
import com.dongseo.server_hello.appt.AppointmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DemoService {
    private final DemoRepository demoRepository;
    private final AppointmentRepository appointmentRepository;

    public DemoService(DemoRepository demoRepository, AppointmentRepository appointmentRepository) {
        this.demoRepository = demoRepository;
        this.appointmentRepository = appointmentRepository;
    }

    // an empty result is still a successful search: 200 with [], never 404
    public List<Demo> search(Integer minCapacity, String keyword) {
        return demoRepository.findByCapacityGreaterThanEqualAndNameContainingIgnoreCase(minCapacity, keyword);
    }

    public long count(int capacity) { return demoRepository.countByCapacityGreaterThanEqual(capacity); }

    public String getNameFromId(Long id) {
        return demoRepository.findById(id).map(Demo::getName)
                .orElseThrow(() -> new NotFoundException("room " + id + " not found"));
    }

    // Wrapper
    public Demo getDemoFromId(Long id) {
        return demoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("room " + id + " not found"));
    }

    @Transactional
    public Demo createDemo(String name, Integer capacity) {
        Demo entry = new Demo(null, name, capacity);
        return demoRepository.save(entry);
    }

    @Transactional
    public Demo updateDemo(Long id, String name, int capacity) {
        Demo demo = demoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("room " + id + " not found"));
        demo.update(name, capacity);
        return demo;
    }

    @Transactional
    public void delete(Long id) {
        // findByIdForUpdate makes sure a DELETE and a booking of one room can't mix
        Demo demo = demoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("room " + id + " not found"));

        // P5: ask first instead of waiting for the foreign key to refuse.
        // the FK stays as a backstop; ApiExceptionHandler turns it into 409 too
        if (appointmentRepository.existsByDemoId(id))
            throw new ConflictException("room " + id + " has reservations");

        demoRepository.delete(demo);
    }
}
